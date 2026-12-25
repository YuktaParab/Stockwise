from __future__ import annotations

from datetime import date, timedelta
from math import cos, isfinite, pi, sin, sqrt
from typing import Any

import numpy as np
import pandas as pd
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, ConfigDict, Field
from sklearn.compose import ColumnTransformer
from sklearn.ensemble import RandomForestRegressor
from sklearn.pipeline import Pipeline
from sklearn.preprocessing import OneHotEncoder

MIN_HISTORY_WEEKS = 8
MIN_PRODUCT_DEMAND_WEEKS = 4
MIN_RF_PRODUCT_DEMAND_WEEKS = 8
MIN_GLOBAL_WEEKS = 52
MIN_GLOBAL_PRODUCTS = 3
MIN_GLOBAL_ROWS = 200
MIN_TRAIN_ROWS = 100
MIN_VALIDATION_ROWS = 20
MIN_VALIDATION_WEEKS = 8
LAG_WEEKS = 8
FORECAST_WEEKS = 6
DEMO_HISTORY_WEEKS = 52
DEMO_SEED = 2026
DEMO_EVALUATION_MIN_WEEKS = DEMO_HISTORY_WEEKS - LAG_WEEKS
FEATURE_COLUMNS = [
    "category",
    "lag_1",
    "lag_2",
    "lag_4",
    "lag_8",
    "mean_4",
    "mean_8",
    "week_sin",
    "week_cos",
    "month",
]
CATEGORICAL_COLUMNS = ["category"]


class ApiModel(BaseModel):
    model_config = ConfigDict(alias_generator=lambda name: name, populate_by_name=True)


class DemandWeek(ApiModel):
    weekStart: date
    quantity: float = Field(ge=0, allow_inf_nan=False)


class ProductSeries(ApiModel):
    productId: int
    category: str
    weeklyDemand: list[DemandWeek]


class ForecastRequest(ApiModel):
    targetProductId: int
    products: list[ProductSeries]


class DemoProduct(ApiModel):
    model_config = ConfigDict(populate_by_name=True, extra="forbid")

    productId: int = Field(gt=0)
    category: str = ""


class DemoForecastRequest(ApiModel):
    model_config = ConfigDict(populate_by_name=True, extra="forbid")

    targetProductId: int = Field(gt=0)
    products: list[DemoProduct] = Field(min_length=5, max_length=10)


class WeeklyForecast(ApiModel):
    weekStart: date
    quantity: float


class ValidationMetrics(ApiModel):
    mae: float | None = None
    rmse: float | None = None
    wape: float | None = None
    randomForestMae: float | None = None
    randomForestRmse: float | None = None
    randomForestWape: float | None = None
    baselineMae: float | None = None
    baselineRmse: float | None = None
    baselineWape: float | None = None
    validationSamples: int = 0


class ForecastResponse(ApiModel):
    productId: int
    status: str
    modelName: str
    quality: str
    baselineFallback: bool
    message: str
    usableWeeks: int
    demandWeeks: int
    weeklyForecast: list[WeeklyForecast]
    metrics: ValidationMetrics | None = None


class DemoForecastResult(ApiModel):
    forecast: ForecastResponse
    historicalDemand: list[WeeklyForecast]
    syntheticSeed: int
    syntheticProductCount: int
    syntheticPattern: str
    dataLabel: str


app = FastAPI(
    title="StockWise local demand forecasting",
    docs_url=None,
    redoc_url=None,
)


def _dense_series(product: ProductSeries) -> list[tuple[date, float]]:
    if not product.weeklyDemand:
        return []
    values: dict[date, float] = {}
    for point in product.weeklyDemand:
        if point.weekStart.weekday() != 0:
            raise ValueError("Every weekly demand bucket must start on a Monday.")
        values[point.weekStart] = values.get(point.weekStart, 0.0) + float(point.quantity)
    start = min(values)
    end = max(values)
    weeks = pd.date_range(start=start, end=end, freq="7D")
    return [(week.date(), values.get(week.date(), 0.0)) for week in weeks]


def _features(
    history: list[float],
    category: str,
    target_week: date,
) -> dict[str, Any]:
    previous = np.asarray(history[-LAG_WEEKS:], dtype=float)
    week_of_year = target_week.isocalendar().week
    return {
        "category": category or "Uncategorized",
        "lag_1": float(previous[-1]),
        "lag_2": float(previous[-2]),
        "lag_4": float(previous[-4]),
        "lag_8": float(previous[-8]),
        "mean_4": float(np.mean(previous[-4:])),
        "mean_8": float(np.mean(previous[-8:])),
        "week_sin": sin(2 * pi * week_of_year / 52.0),
        "week_cos": cos(2 * pi * week_of_year / 52.0),
        "month": target_week.month,
    }


def _training_frame(
    products: list[ProductSeries],
    series_by_id: dict[int, list[tuple[date, float]]],
) -> pd.DataFrame:
    rows: list[dict[str, Any]] = []
    metadata = {product.productId: product for product in products}
    for product_id, weekly_values in series_by_id.items():
        if len(weekly_values) <= LAG_WEEKS:
            continue
        dates = [week for week, _ in weekly_values]
        values = [quantity for _, quantity in weekly_values]
        category = metadata[product_id].category
        for index in range(LAG_WEEKS, len(values)):
            features = _features(values[:index], category, dates[index])
            features["product_id"] = str(product_id)
            features["target_week"] = dates[index]
            features["target"] = values[index]
            rows.append(features)
    return pd.DataFrame(rows)


def _metric_values(actual: np.ndarray, predicted: np.ndarray) -> tuple[float, float, float | None]:
    errors = actual - predicted
    mae = float(np.mean(np.abs(errors)))
    rmse = float(sqrt(np.mean(np.square(errors))))
    denominator = float(np.sum(np.abs(actual)))
    wape = float(np.sum(np.abs(errors)) / denominator) if denominator > 0 else None
    return mae, rmse, wape


def _new_model() -> Pipeline:
    preprocessing = ColumnTransformer(
        transformers=[
            (
                "categorical",
                OneHotEncoder(handle_unknown="ignore"),
                CATEGORICAL_COLUMNS,
            )
        ],
        remainder="passthrough",
    )
    return Pipeline(
        steps=[
            ("preprocessing", preprocessing),
            (
                "regressor",
                RandomForestRegressor(
                    n_estimators=120,
                    min_samples_leaf=2,
                    random_state=42,
                    n_jobs=1,
                ),
            ),
        ]
    )


def _evaluate_global(
    frame: pd.DataFrame,
    products: list[ProductSeries],
    minimum_global_weeks: int = MIN_GLOBAL_WEEKS,
) -> dict[str, Any] | None:
    if frame.empty:
        return None
    demand_weeks_by_product = {
        product.productId: sum(quantity > 0 for _, quantity in _dense_series(product))
        for product in products
    }
    active_products = sum(
        demand_weeks_by_product.get(product_id, 0) >= MIN_RF_PRODUCT_DEMAND_WEEKS
        for product_id in frame["product_id"].astype(int).unique()
    )
    unique_weeks = sorted(frame["target_week"].unique())
    if (
        len(unique_weeks) < minimum_global_weeks
        or active_products < MIN_GLOBAL_PRODUCTS
        or len(frame) < MIN_GLOBAL_ROWS
    ):
        return None

    split_index = int(len(unique_weeks) * 0.8)
    if split_index < 26 or len(unique_weeks) - split_index < MIN_VALIDATION_WEEKS:
        return None
    cutoff = unique_weeks[split_index]
    training = frame.loc[frame["target_week"] < cutoff]
    validation = frame.loc[frame["target_week"] >= cutoff]
    if (
        len(training) < MIN_TRAIN_ROWS
        or len(validation) < MIN_VALIDATION_ROWS
        or validation["target_week"].nunique() < MIN_VALIDATION_WEEKS
    ):
        return None

    validation_model = _new_model()
    validation_model.fit(training[FEATURE_COLUMNS], training["target"])
    actual = validation["target"].to_numpy(dtype=float)
    rf_predictions = np.maximum(
        0.0,
        validation_model.predict(validation[FEATURE_COLUMNS]),
    )
    baseline_predictions = validation["mean_4"].to_numpy(dtype=float)
    rf_mae, rf_rmse, rf_wape = _metric_values(actual, rf_predictions)
    baseline_mae, baseline_rmse, baseline_wape = _metric_values(actual, baseline_predictions)
    rf_wins = rf_mae < baseline_mae and (
        rf_wape is None
        or baseline_wape is None
        or rf_wape < baseline_wape
    )

    selected_mae, selected_rmse, selected_wape = (
        (rf_mae, rf_rmse, rf_wape)
        if rf_wins
        else (baseline_mae, baseline_rmse, baseline_wape)
    )
    metrics = ValidationMetrics(
        mae=selected_mae,
        rmse=selected_rmse,
        wape=selected_wape,
        randomForestMae=rf_mae,
        randomForestRmse=rf_rmse,
        randomForestWape=rf_wape,
        baselineMae=baseline_mae,
        baselineRmse=baseline_rmse,
        baselineWape=baseline_wape,
        validationSamples=len(validation),
    )
    if not rf_wins:
        return {"model": None, "model_name": "MOVING_AVERAGE_BASELINE", "metrics": metrics}

    final_model = _new_model()
    final_model.fit(frame[FEATURE_COLUMNS], frame["target"])
    return {"model": final_model, "model_name": "RANDOM_FOREST", "metrics": metrics}


def _metrics_quality(metrics: ValidationMetrics | None, model_name: str) -> str:
    if model_name != "RANDOM_FOREST" or metrics is None or metrics.wape is None:
        return "LOW"
    if metrics.validationSamples >= 100 and metrics.wape <= 0.15:
        return "HIGH"
    if metrics.validationSamples >= 40 and metrics.wape <= 0.30:
        return "MEDIUM"
    return "LOW"


def _forecast(request: ForecastRequest, *, demo_mode: bool = False) -> ForecastResponse:
    products_by_id = {product.productId: product for product in request.products}
    target = products_by_id.get(request.targetProductId)
    if target is None:
        raise ValueError("The requested product is not included in the forecasting input.")
    series_by_id = {
        product.productId: _dense_series(product)
        for product in request.products
    }
    target_series = series_by_id[request.targetProductId]
    usable_weeks = len(target_series)
    demand_weeks = sum(quantity > 0 for _, quantity in target_series)
    if not target_series:
        return ForecastResponse(
            productId=request.targetProductId,
            status="INSUFFICIENT_DATA",
            modelName="INSUFFICIENT_DATA",
            quality="INSUFFICIENT_DATA",
            baselineFallback=False,
            message="No DELIVERED order-item demand history exists for this product; no forecast is generated.",
            usableWeeks=0,
            demandWeeks=0,
            weeklyForecast=[],
        )
    if usable_weeks < MIN_HISTORY_WEEKS or demand_weeks < MIN_PRODUCT_DEMAND_WEEKS:
        return ForecastResponse(
            productId=request.targetProductId,
            status="INSUFFICIENT_DATA",
            modelName="INSUFFICIENT_DATA",
            quality="INSUFFICIENT_DATA",
            baselineFallback=False,
            message=(
                f"Only {usable_weeks} usable weeks and {demand_weeks} non-zero demand weeks are available; "
                f"at least {MIN_HISTORY_WEEKS} observed weeks and {MIN_PRODUCT_DEMAND_WEEKS} demand weeks "
                "are required for a non-fabricated baseline."
            ),
            usableWeeks=usable_weeks,
            demandWeeks=demand_weeks,
            weeklyForecast=[],
        )

    frame = _training_frame(request.products, series_by_id)
    evaluation = _evaluate_global(
        frame,
        request.products,
        minimum_global_weeks=(
            DEMO_EVALUATION_MIN_WEEKS if demo_mode else MIN_GLOBAL_WEEKS
        ),
    )
    is_sparse = demand_weeks < MIN_RF_PRODUCT_DEMAND_WEEKS or usable_weeks < MIN_GLOBAL_WEEKS
    use_random_forest = (
        evaluation is not None
        and evaluation["model"] is not None
        and not is_sparse
    )
    if use_random_forest:
        model_name = "RANDOM_FOREST"
        model = evaluation["model"]
        baseline_fallback = False
        metrics = evaluation["metrics"]
        message = (
            "A global Random Forest was selected because it improved on the moving-average baseline "
            "in chronological validation."
        )
    else:
        model_name = "MOVING_AVERAGE_BASELINE"
        model = None
        baseline_fallback = True
        metrics = evaluation["metrics"] if evaluation is not None else None
        if metrics is not None:
            metrics = metrics.model_copy(
                update={
                    "mae": metrics.baselineMae,
                    "rmse": metrics.baselineRmse,
                    "wape": metrics.baselineWape,
                }
            )
        if is_sparse:
            message = "This product has sparse weekly history; a four-week moving-average baseline is used."
        elif evaluation is None:
            message = (
                "The global Random Forest did not have enough history for chronological validation; "
                "a four-week moving-average baseline is used."
            )
        else:
            message = (
                "The global Random Forest did not outperform the moving-average baseline in chronological "
                "validation; the baseline is used."
            )
    quality = _metrics_quality(metrics, model_name)
    history = [quantity for _, quantity in target_series]
    last_week = target_series[-1][0]
    category = target.category or "Uncategorized"
    predictions: list[WeeklyForecast] = []
    for step in range(1, FORECAST_WEEKS + 1):
        target_week = last_week + timedelta(weeks=step)
        if model is None:
            prediction = float(np.mean(history[-4:]))
        else:
            row = pd.DataFrame(
                [_features(history, category, target_week)],
                columns=FEATURE_COLUMNS,
            )
            prediction = float(model.predict(row)[0])
        if not isfinite(prediction):
            raise ValueError("The forecasting model returned a non-finite prediction.")
        prediction = round(max(0.0, prediction), 4)
        predictions.append(WeeklyForecast(weekStart=target_week, quantity=prediction))
        history.append(prediction)

    return ForecastResponse(
        productId=request.targetProductId,
        status="FORECAST_READY",
        modelName=model_name,
        quality=quality,
        baselineFallback=baseline_fallback,
        message=message,
        usableWeeks=usable_weeks,
        demandWeeks=demand_weeks,
        weeklyForecast=predictions,
        metrics=metrics,
    )


def _generate_synthetic_products(
    products: list[DemoProduct],
    *,
    seed: int = DEMO_SEED,
    last_week: date | None = None,
) -> tuple[list[ProductSeries], dict[int, str]]:
    product_ids = [product.productId for product in products]
    if len(products) < 5 or len(products) > 10:
        raise ValueError("Demo mode requires between 5 and 10 existing products.")
    if len(set(product_ids)) != len(product_ids):
        raise ValueError("Demo mode requires unique product IDs.")

    completed_week = last_week or (
        date.today() - timedelta(days=date.today().weekday() + 7)
    )
    if completed_week.weekday() != 0:
        raise ValueError("The final synthetic week must start on a Monday.")
    first_week = completed_week - timedelta(weeks=DEMO_HISTORY_WEEKS - 1)
    patterns = ("STABLE", "SEASONAL", "FLUCTUATING")
    generated: list[ProductSeries] = []
    patterns_by_id: dict[int, str] = {}

    for index, product in enumerate(sorted(products, key=lambda item: item.productId)):
        pattern = patterns[index % len(patterns)]
        patterns_by_id[product.productId] = pattern
        rng = np.random.default_rng(np.random.SeedSequence([seed, product.productId]))
        base = 12 + (index % 5) * 3
        spike_weeks = set(
            rng.choice(DEMO_HISTORY_WEEKS, size=4, replace=False).tolist()
        ) if pattern == "FLUCTUATING" else set()
        points: list[DemandWeek] = []

        for week_index in range(DEMO_HISTORY_WEEKS):
            if pattern == "STABLE":
                expected = base * (1 + 0.06 * week_index / (DEMO_HISTORY_WEEKS - 1))
                noise_scale = base * 0.06
            elif pattern == "SEASONAL":
                seasonal_factor = 1 + 0.55 * cos(
                    2 * pi * (week_index - 30) / 52.0
                )
                expected = base * seasonal_factor
                noise_scale = base * 0.08
            else:
                expected = base
                noise_scale = base * 0.22

            quantity = max(0, int(round(expected + rng.normal(0, noise_scale))))
            if week_index in spike_weeks:
                quantity += max(1, int(round(base * 0.8)))
            points.append(
                DemandWeek(
                    weekStart=first_week + timedelta(weeks=week_index),
                    quantity=quantity,
                )
            )
        generated.append(
            ProductSeries(
                productId=product.productId,
                category=product.category,
                weeklyDemand=points,
            )
        )

    return generated, patterns_by_id


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "UP", "service": "stockwise-local-forecasting"}


@app.post("/forecast", response_model=ForecastResponse)
def forecast(request: ForecastRequest) -> ForecastResponse:
    try:
        return _forecast(request)
    except ValueError as error:
        raise HTTPException(status_code=422, detail=str(error)) from error


@app.post("/demo/forecast", response_model=DemoForecastResult)
def demo_forecast(request: DemoForecastRequest) -> DemoForecastResult:
    try:
        products, patterns_by_id = _generate_synthetic_products(request.products)
        if request.targetProductId not in patterns_by_id:
            raise ValueError("The target product must be one of the demo products.")
        forecast_request = ForecastRequest(
            targetProductId=request.targetProductId,
            products=products,
        )
        result = _forecast(forecast_request, demo_mode=True)
    except ValueError as error:
        raise HTTPException(status_code=422, detail=str(error)) from error

    if result.status != "FORECAST_READY":
        raise HTTPException(
            status_code=500,
            detail="The synthetic dataset did not meet the forecasting requirements.",
        )
    target = next(
        product for product in products if product.productId == request.targetProductId
    )
    return DemoForecastResult(
        forecast=result,
        historicalDemand=[
            WeeklyForecast(weekStart=point.weekStart, quantity=point.quantity)
            for point in target.weeklyDemand
        ],
        syntheticSeed=DEMO_SEED,
        syntheticProductCount=len(products),
        syntheticPattern=patterns_by_id[request.targetProductId],
        dataLabel="DEMO / SYNTHETIC DATA",
    )
