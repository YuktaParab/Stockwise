import unittest
from datetime import date, timedelta
from statistics import pstdev

import numpy as np
from pydantic import ValidationError

from app import (
    DEMO_SEED,
    DemoForecastRequest,
    DemoProduct,
    DemandWeek,
    ForecastRequest,
    ProductSeries,
    _forecast,
    _generate_synthetic_products,
    _metric_values,
    demo_forecast,
)


class DemandForecastTests(unittest.TestCase):
    def test_empty_history_returns_insufficient_data_without_predictions(self):
        response = _forecast(
            ForecastRequest(
                targetProductId=1,
                products=[ProductSeries(productId=1, category="Tools", weeklyDemand=[])],
            )
        )

        self.assertEqual(response.status, "INSUFFICIENT_DATA")
        self.assertEqual(response.modelName, "INSUFFICIENT_DATA")
        self.assertEqual(response.weeklyForecast, [])
        self.assertIsNone(response.metrics)

    def test_history_below_either_minimum_returns_no_forecast(self):
        start = date(2025, 1, 6)
        histories = (
            [4, 0, 5, 0, 4, 0, 5],
            [4, 0, 5, 0, 4, 0, 0, 0],
        )

        for quantities in histories:
            with self.subTest(quantities=quantities):
                response = _forecast(
                    ForecastRequest(
                        targetProductId=1,
                        products=[
                            ProductSeries(
                                productId=1,
                                category="Tools",
                                weeklyDemand=[
                                    DemandWeek(
                                        weekStart=start + timedelta(weeks=index),
                                        quantity=quantity,
                                    )
                                    for index, quantity in enumerate(quantities)
                                ],
                            )
                        ],
                    )
                )

                self.assertEqual(response.status, "INSUFFICIENT_DATA")
                self.assertEqual(response.weeklyForecast, [])
                self.assertIsNone(response.metrics)

    def test_validation_metrics_use_mae_rmse_and_wape_definitions(self):
        mae, rmse, wape = _metric_values(
            np.array([1.0, 3.0, 5.0]),
            np.array([2.0, 1.0, 5.0]),
        )

        self.assertEqual(mae, 1.0)
        self.assertAlmostEqual(rmse, (5 / 3) ** 0.5)
        self.assertAlmostEqual(wape, 1 / 3)
        self.assertIsNone(
            _metric_values(np.array([0.0, 0.0]), np.array([1.0, 2.0]))[2]
        )

    def test_sparse_history_uses_labeled_moving_average_fallback(self):
        start = date(2025, 1, 6)
        weeks = [
            DemandWeek(weekStart=start + timedelta(weeks=index), quantity=quantity)
            for index, quantity in enumerate([4, 0, 5, 0, 4, 0, 5, 0, 0, 0])
        ]
        response = _forecast(
            ForecastRequest(
                targetProductId=1,
                products=[ProductSeries(productId=1, category="Tools", weeklyDemand=weeks)],
            )
        )

        self.assertEqual(response.status, "FORECAST_READY")
        self.assertEqual(response.modelName, "MOVING_AVERAGE_BASELINE")
        self.assertTrue(response.baselineFallback)
        self.assertEqual(len(response.weeklyForecast), 6)
        self.assertTrue(all(point.quantity >= 0 for point in response.weeklyForecast))

    def test_sufficient_history_uses_chronological_validation_before_forecasting(self):
        start = date(2024, 1, 1)
        products = []
        for product_id in range(1, 5):
            weeks = [
                DemandWeek(
                    weekStart=start + timedelta(weeks=index),
                    quantity=8 + product_id + (index % 11),
                )
                for index in range(70)
            ]
            products.append(
                ProductSeries(productId=product_id, category=f"Category {product_id % 2}", weeklyDemand=weeks)
            )
        response = _forecast(ForecastRequest(targetProductId=1, products=products))

        self.assertEqual(response.status, "FORECAST_READY")
        self.assertIsNotNone(response.metrics)
        self.assertGreater(response.metrics.validationSamples, 0)
        self.assertIsNotNone(response.metrics.randomForestMae)
        self.assertIsNotNone(response.metrics.baselineMae)
        self.assertEqual(len(response.weeklyForecast), 6)

    def test_synthetic_generator_creates_product_specific_reproducible_patterns(self):
        metadata = [
            DemoProduct(productId=product_id, category=f"Category {product_id % 2}")
            for product_id in range(1, 6)
        ]
        last_week = date(2025, 12, 29)

        first, patterns = _generate_synthetic_products(
            metadata,
            seed=DEMO_SEED,
            last_week=last_week,
        )
        repeated, repeated_patterns = _generate_synthetic_products(
            metadata,
            seed=DEMO_SEED,
            last_week=last_week,
        )
        changed_seed, _ = _generate_synthetic_products(
            metadata,
            seed=DEMO_SEED + 1,
            last_week=last_week,
        )

        self.assertEqual(first, repeated)
        self.assertEqual(patterns, repeated_patterns)
        self.assertNotEqual(first, changed_seed)
        self.assertEqual(len(first), 5)
        self.assertTrue(all(len(product.weeklyDemand) == 52 for product in first))
        self.assertEqual(set(patterns.values()), {"STABLE", "SEASONAL", "FLUCTUATING"})
        self.assertTrue(
            all(point.quantity >= 0 for product in first for point in product.weeklyDemand)
        )

        stable = [point.quantity for point in first[0].weeklyDemand]
        seasonal = [point.quantity for point in first[1].weeklyDemand]
        fluctuating = [point.quantity for point in first[2].weeklyDemand]
        self.assertGreater(pstdev(seasonal), pstdev(stable))
        self.assertGreater(pstdev(fluctuating), pstdev(stable))

    def test_demo_trains_and_chronologically_evaluates_random_forest_and_baseline(self):
        products = [
            DemoProduct(productId=product_id, category=f"Category {product_id % 2}")
            for product_id in range(1, 6)
        ]

        result = demo_forecast(
            DemoForecastRequest(targetProductId=1, products=products)
        )

        self.assertEqual(result.dataLabel, "DEMO / SYNTHETIC DATA")
        self.assertEqual(result.syntheticSeed, DEMO_SEED)
        self.assertEqual(result.syntheticProductCount, 5)
        self.assertEqual(len(result.historicalDemand), 52)
        self.assertEqual(result.forecast.status, "FORECAST_READY")
        self.assertEqual(len(result.forecast.weeklyForecast), 6)
        self.assertIsNotNone(result.forecast.metrics)
        self.assertIsNotNone(result.forecast.metrics.randomForestMae)
        self.assertIsNotNone(result.forecast.metrics.randomForestRmse)
        self.assertIsNotNone(result.forecast.metrics.randomForestWape)
        self.assertIsNotNone(result.forecast.metrics.baselineMae)
        self.assertIsNotNone(result.forecast.metrics.baselineRmse)
        self.assertIsNotNone(result.forecast.metrics.baselineWape)
        self.assertEqual(result.forecast.metrics.validationSamples, 45)

    def test_demo_input_cannot_accept_demand_and_does_not_change_real_empty_history(self):
        with self.assertRaises(ValidationError):
            DemoForecastRequest(
                targetProductId=1,
                products=[
                    {
                        "productId": product_id,
                        "category": "Tools",
                        "weeklyDemand": [],
                    }
                    for product_id in range(1, 6)
                ],
            )

        demo_forecast(
            DemoForecastRequest(
                targetProductId=1,
                products=[
                    DemoProduct(productId=product_id, category="Tools")
                    for product_id in range(1, 6)
                ],
            )
        )
        real_response = _forecast(
            ForecastRequest(
                targetProductId=1,
                products=[ProductSeries(productId=1, category="Tools", weeklyDemand=[])],
            )
        )

        self.assertEqual(real_response.status, "INSUFFICIENT_DATA")
        self.assertEqual(real_response.weeklyForecast, [])


if __name__ == "__main__":
    unittest.main()
