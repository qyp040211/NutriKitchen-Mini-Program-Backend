package org.example.back.util;

import jakarta.servlet.http.HttpServletRequest;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.interceptor.JwtInterceptor;

public final class AuthContext {

    private AuthContext() {
    }

    public static Long requireUserId(HttpServletRequest request) {
        Object userId = request.getAttribute(JwtInterceptor.ATTR_USER_ID);
        if (userId instanceof Long id) {
            return id;
        }
        if (userId instanceof Number number) {
            return number.longValue();
        }
        throw new BizException(ResultCode.AUTH_TOKEN_INVALID);
    }

    public static Integer requireRole(HttpServletRequest request) {
        Object role = request.getAttribute(JwtInterceptor.ATTR_ROLE);
        if (role instanceof Integer r) {
            return r;
        }
        if (role instanceof Number number) {
            return number.intValue();
        }
        throw new BizException(ResultCode.AUTH_TOKEN_INVALID);
    }

    public static void requireAdmin(HttpServletRequest request) {
        Integer role = requireRole(request);
        if (role == null || role != 1) {
            throw new BizException(ResultCode.AUTH_FORBIDDEN);
        }
    }
}
