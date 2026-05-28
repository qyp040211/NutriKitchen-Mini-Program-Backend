package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.SearchLog;
import org.example.back.repository.SearchLogRepository;
import org.example.back.service.SearchLogService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Slf4j
@Service
@RequiredArgsConstructor
public class SearchLogServiceImpl implements SearchLogService {

    private static final DateTimeFormatter DAY_FORMATTER = DateTimeFormatter.BASIC_ISO_DATE;
    private static final Duration DAILY_TTL = Duration.ofDays(40);

    private final SearchLogRepository searchLogRepository;
    private final StringRedisTemplate stringRedisTemplate;

    @Override
    @Transactional
    public void recordSearch(Long userId, String keyword, Integer source) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isBlank()) {
            throw new BizException(ResultCode.PARAM_ERROR, "keyword 不能为空");
        }
        if (kw.length() > 64) {
            throw new BizException(ResultCode.PARAM_ERROR, "keyword 长度不能超过64");
        }
        int src = (source == null ? 1 : source);

        SearchLog logRow = new SearchLog();
        logRow.setUserId(userId);
        logRow.setKeyword(kw);
        logRow.setSource(src);
        searchLogRepository.save(logRow);

        String key = "search:count:daily:" + DAY_FORMATTER.format(LocalDate.now());
        try {
            Boolean existed = stringRedisTemplate.hasKey(key);
            stringRedisTemplate.opsForZSet().incrementScore(key, kw, 1D);
            if (Boolean.FALSE.equals(existed)) {
                stringRedisTemplate.expire(key, DAILY_TTL);
            }
        } catch (Exception ex) {
            log.warn("write search hot word to redis failed: key={}, keyword={}", key, kw, ex);
        }
    }
}
