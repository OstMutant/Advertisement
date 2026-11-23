package org.ost.marketplace.ui.query.filter;

/** Copies and updates a filter DTO; implemented by MapStruct mappers. */
public interface FilterMapper<T> {

    void update(T target, T source);

    T copy(T source);
}
