package com.example.clinic2.service;

import com.example.clinic2.exception.InvalidSortPropertyException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

public final class SortValidator {

    private SortValidator() {
    }

    public static void validate(Pageable pageable, Set<String> allowedFields) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return;
        }
        for (Sort.Order order : pageable.getSort()) {
            if (!allowedFields.contains(order.getProperty())) {
                throw new InvalidSortPropertyException(
                        "Invalid sort property: '" + order.getProperty() + "'. Allowed: " + allowedFields
                );
            }
        }
    }
}
