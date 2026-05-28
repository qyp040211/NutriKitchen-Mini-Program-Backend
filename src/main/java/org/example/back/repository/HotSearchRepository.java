package org.example.back.repository;

import org.example.back.domain.entity.HotSearch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HotSearchRepository extends JpaRepository<HotSearch, Long> {

    List<HotSearch> findByStatusOrderBySortOrderAscIdAsc(Integer status);
}
