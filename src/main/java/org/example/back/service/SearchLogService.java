package org.example.back.service;

public interface SearchLogService {

    void recordSearch(Long userId, String keyword, Integer source);
}
