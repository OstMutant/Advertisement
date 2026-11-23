package org.ost.query.sort;

import lombok.NonNull;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** A Pageable with an arbitrary row offset, unlike PageRequest whose offset is always page * size. */
public record OffsetPageable(long offset, int limit, @NonNull Sort sort) implements Pageable {

    @Override
    public int getPageNumber() {
        return limit == 0 ? 0 : (int) (offset / limit);
    }

    @Override
    public int getPageSize() {
        return limit;
    }

    @Override
    public long getOffset() {
        return offset;
    }

    @Override
    public @org.jspecify.annotations.NonNull Sort getSort() {
        return sort;
    }

    @Override
    public @org.jspecify.annotations.NonNull Pageable next() {
        return new OffsetPageable(offset + limit, limit, sort);
    }

    @Override
    public @org.jspecify.annotations.NonNull Pageable previousOrFirst() {
        return hasPrevious() ? new OffsetPageable(Math.max(0, offset - limit), limit, sort) : first();
    }

    @Override
    public @org.jspecify.annotations.NonNull Pageable first() {
        return new OffsetPageable(0, limit, sort);
    }

    @Override
    public @org.jspecify.annotations.NonNull Pageable withPage(int pageNumber) {
        return new OffsetPageable((long) pageNumber * limit, limit, sort);
    }

    @Override
    public boolean hasPrevious() {
        return offset > 0;
    }
}
