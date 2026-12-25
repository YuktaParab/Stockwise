package com.stockwise.service;

import com.stockwise.dto.SupplierRequest;
import com.stockwise.dto.SupplierResponse;
import com.stockwise.entity.Supplier;
import com.stockwise.exception.SupplierHasOrdersException;
import com.stockwise.exception.SupplierNotFoundException;
import com.stockwise.repository.OrderRepository;
import com.stockwise.repository.SupplierRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final OrderRepository orderRepository;

    public SupplierService(SupplierRepository supplierRepository, OrderRepository orderRepository) {
        this.supplierRepository = supplierRepository;
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public List<SupplierResponse> getAll() {
        return supplierRepository.findAllByOrderBySupplierNameAsc().stream()
                .map(SupplierResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public SupplierResponse getById(Long id) {
        return SupplierResponse.from(findSupplier(id));
    }

    @Transactional
    public SupplierResponse create(SupplierRequest request) {
        return SupplierResponse.from(supplierRepository.saveAndFlush(toSupplier(request)));
    }

    @Transactional
    public SupplierResponse update(Long id, SupplierRequest request) {
        Supplier supplier = findSupplier(id);
        supplier.setSupplierName(request.supplierName().trim());
        supplier.setContactPerson(request.contactPerson().trim());
        supplier.setEmail(request.email().trim().toLowerCase(Locale.ROOT));
        supplier.setPhone(request.phone().trim());
        supplier.setAddress(request.address().trim());
        supplier.setStatus(request.status());
        return SupplierResponse.from(supplierRepository.saveAndFlush(supplier));
    }

    @Transactional
    public void delete(Long id) {
        Supplier supplier = findSupplier(id);
        if (orderRepository.existsBySupplierId(id)) {
            throw new SupplierHasOrdersException();
        }
        try {
            supplierRepository.delete(supplier);
            supplierRepository.flush();
        } catch (DataIntegrityViolationException exception) {
            throw new SupplierHasOrdersException();
        }
    }

    private Supplier findSupplier(Long id) {
        return supplierRepository.findById(id).orElseThrow(() -> new SupplierNotFoundException(id));
    }

    private Supplier toSupplier(SupplierRequest request) {
        return new Supplier(
                request.supplierName().trim(),
                request.contactPerson().trim(),
                request.email().trim().toLowerCase(Locale.ROOT),
                request.phone().trim(),
                request.address().trim(),
                request.status()
        );
    }
}
