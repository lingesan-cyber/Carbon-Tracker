package com.carbon.carbondet.dto;

import com.carbon.carbondet.enums.Role;
import jakarta.validation.constraints.NotNull;

public record AdminRoleRequest(@NotNull(message = "Role is required") Role role) {
}
