package com.BidMatrix.dao;

import java.util.List;
import java.util.Optional;

/** Generic DAO interface: T = entity type. Each DAO implements it for its own entity. */
public interface Dao<T> {
    Optional<T> findById(int id);
    List<T> findAll();
}
