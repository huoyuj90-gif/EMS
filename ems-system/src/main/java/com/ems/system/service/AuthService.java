package com.ems.system.service;

import com.ems.system.dto.ChangePasswordDTO;
import com.ems.system.dto.LoginDTO;
import com.ems.system.vo.LoginVO;
import com.ems.system.vo.UserVO;

/**
 * 认证服务。V1.0 使用 JWT 无状态认证，登出仅清前端 token。
 */
public interface AuthService {

    LoginVO login(LoginDTO dto);

    UserVO currentUser();

    void changePassword(ChangePasswordDTO dto);
}
