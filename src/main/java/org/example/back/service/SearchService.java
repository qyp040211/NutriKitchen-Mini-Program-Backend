package org.example.back.service;

import java.util.List;

public interface SearchService {

    List<?> search(String q, String type, int page, int size);
}
