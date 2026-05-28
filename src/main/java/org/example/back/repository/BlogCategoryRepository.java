package org.example.back.repository;

import org.example.back.domain.entity.BlogCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BlogCategoryRepository extends JpaRepository<BlogCategory, Integer> {

    List<BlogCategory> findByIsShowOrderBySortOrderAscIdAsc(Integer isShow);

    Optional<BlogCategory> findByIdAndIsShow(Integer id, Integer isShow);

    Optional<BlogCategory> findFirstByIsDefaultAndIsShowOrderBySortOrderAscIdAsc(Integer isDefault, Integer isShow);
}
