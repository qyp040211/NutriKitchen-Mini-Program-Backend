package org.example.back.controller.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DevLoginReq {

    @NotBlank(message = "virtualOpenid 不能为空")
    @Size(max = 64, message = "virtualOpenid 长度不能超过64")
    private String virtualOpenid;
}
