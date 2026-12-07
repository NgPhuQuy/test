package com.eeasyshopping.notificationservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;

public record NotificationEventRequest(
        @NotBlank(message = "userId không được để trống")
        @Size(max = 36, message = "userId tối đa 36 ký tự")
        String userId,

        @Size(max = 255, message = "email tối đa 255 ký tự")
        String email,

        @NotBlank(message = "eventType không được để trống")
        @Size(max = 64, message = "eventType tối đa 64 ký tự")
        String eventType,

        @NotBlank(message = "title không được để trống")
        @Size(max = 255, message = "title tối đa 255 ký tự")
        String title,

        @NotBlank(message = "content không được để trống")
        String content,

        Map<String, Object> metadata
) {
}
