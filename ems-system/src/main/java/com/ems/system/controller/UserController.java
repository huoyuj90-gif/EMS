package com.ems.system.controller;

import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.common.security.RequireRole;
import com.ems.common.security.Role;
import com.ems.system.dto.UserCreateDTO;
import com.ems.system.dto.UserQuery;
import com.ems.system.dto.UserStatusDTO;
import com.ems.system.dto.UserUpdateDTO;
import com.ems.system.service.UserService;
import com.ems.system.vo.UserRowVO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户管理接口（《03》3.1），仅系统管理员可用。
 */
@RestController
@RequestMapping("/api/system/users")
@RequiredArgsConstructor
@RequireRole(Role.ADMIN)
public class UserController {

    private final UserService userService;

    @GetMapping
    public Result<PageResult<UserRowVO>> page(UserQuery query) {
        return Result.ok(userService.page(query));
    }

    @PostMapping
    public Result<UserRowVO> create(@RequestBody @Valid UserCreateDTO dto) {
        return Result.ok(userService.create(dto));
    }

    @GetMapping("/{id}")
    public Result<UserRowVO> detail(@PathVariable Long id) {
        return Result.ok(userService.detail(id));
    }

    @PutMapping("/{id}")
    public Result<UserRowVO> update(@PathVariable Long id, @RequestBody @Valid UserUpdateDTO dto) {
        return Result.ok(userService.update(id, dto));
    }

    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestBody @Valid UserStatusDTO dto) {
        userService.updateStatus(id, dto.getStatus());
        return Result.ok();
    }

    /** 重置为默认密码 123456，响应不回显密码。 */
    @PutMapping("/{id}/reset-password")
    public Result<Void> resetPassword(@PathVariable Long id) {
        userService.resetPassword(id);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.ok();
    }
}
