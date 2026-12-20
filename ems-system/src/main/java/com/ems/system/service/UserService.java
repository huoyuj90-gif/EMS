package com.ems.system.service;

import com.ems.common.api.PageResult;
import com.ems.system.dto.UserCreateDTO;
import com.ems.system.dto.UserQuery;
import com.ems.system.dto.UserUpdateDTO;
import com.ems.system.vo.UserRowVO;

/**
 * 用户管理（《03》3.1）。角色/车间组合与主管标记的合法性在 Service 强校验。
 */
public interface UserService {

    PageResult<UserRowVO> page(UserQuery query);

    UserRowVO detail(Long id);

    UserRowVO create(UserCreateDTO dto);

    UserRowVO update(Long id, UserUpdateDTO dto);

    void updateStatus(Long id, Integer status);

    void resetPassword(Long id);

    void delete(Long id);
}
