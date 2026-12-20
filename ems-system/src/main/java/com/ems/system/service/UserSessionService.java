package com.ems.system.service;

import com.ems.common.security.LoginUser;

/**
 * 每次请求的会话复核（T07）：token 里只有签发时的快照，
 * 用户被停用 / 删除 / 改角色后必须在下一次请求生效，否则停用账号仍可使用 12 小时。
 */
public interface UserSessionService {

    /**
     * @param tokenUser token 中解析出的用户
     * @return 以数据库为准的最新登录用户（角色、车间、主管标记可能已变化）
     * @throws com.ems.common.exception.BizException 401 账号已停用或不存在
     */
    LoginUser verify(LoginUser tokenUser);
}
