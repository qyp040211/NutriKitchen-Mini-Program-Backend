package org.example.back.service;

import org.example.back.controller.dto.DevLoginResp;

public interface AuthService {

    DevLoginResp devLogin(String virtualOpenid);
}
