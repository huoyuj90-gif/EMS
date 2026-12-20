package com.ems.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.api.OptionVO;
import com.ems.common.enums.CodedEnum;
import com.ems.common.enums.EquipmentStatus;
import com.ems.common.enums.LocationLevel;
import com.ems.common.enums.OrderType;
import com.ems.common.enums.Priority;
import com.ems.common.enums.RequestStatus;
import com.ems.common.enums.StockChangeType;
import com.ems.common.enums.SupplementStatus;
import com.ems.common.enums.WorkOrderAction;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.common.security.Role;
import com.ems.system.entity.SysDepartment;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysDepartmentMapper;
import com.ems.system.mapper.SysUserMapper;
import com.ems.system.service.DictService;
import com.ems.system.service.MetaService;
import com.ems.system.vo.DictItemVO;
import com.ems.system.vo.MetaUserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 元数据下发实现。枚举以 Java enum 为唯一来源（《02》2），前端不得硬编码中文。
 */
@Service
@RequiredArgsConstructor
public class MetaServiceImpl implements MetaService {

    private final DictService dictService;
    private final SysUserMapper userMapper;
    private final SysDepartmentMapper departmentMapper;

    @Override
    public Map<String, List<OptionVO>> enums() {
        Map<String, List<OptionVO>> result = new LinkedHashMap<>();
        result.put("role", Arrays.stream(Role.values())
                .map(role -> new OptionVO(role.name(), role.getLabel()))
                .toList());
        result.put("workOrderStatus", options(WorkOrderStatus.values()));
        result.put("equipmentStatus", options(EquipmentStatus.values()));
        result.put("priority", options(Priority.values()));
        result.put("orderType", options(OrderType.values()));
        result.put("requestStatus", options(RequestStatus.values()));
        result.put("supplementStatus", options(SupplementStatus.values()));
        result.put("locationLevel", options(LocationLevel.values()));
        result.put("stockChangeType", options(StockChangeType.values()));
        result.put("workOrderAction", options(WorkOrderAction.values()));
        return result;
    }

    @Override
    public List<DictItemVO> dicts(String typeCode) {
        return dictService.listEnabled(typeCode);
    }

    @Override
    public List<MetaUserVO> technicians() {
        LambdaQueryWrapper<SysUser> wrapper = Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRole, Role.TECHNICIAN.name())
                .eq(SysUser::getStatus, 1)
                .orderByAsc(SysUser::getId);
        return toMetaUsers(userMapper.selectList(wrapper));
    }

    @Override
    public List<MetaUserVO> supervisors(Long deptId) {
        LambdaQueryWrapper<SysUser> wrapper = Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getRole, Role.OPERATOR.name())
                .eq(SysUser::getIsSupervisor, 1)
                .eq(SysUser::getStatus, 1)
                .orderByAsc(SysUser::getId);
        if (deptId != null) {
            wrapper.eq(SysUser::getDeptId, deptId);
        }
        return toMetaUsers(userMapper.selectList(wrapper));
    }

    private List<MetaUserVO> toMetaUsers(List<SysUser> users) {
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysDepartment::getId, SysDepartment::getName, (a, b) -> a));
        return users.stream()
                .map(user -> MetaUserVO.builder()
                        .id(user.getId())
                        .username(user.getUsername())
                        .realName(user.getRealName())
                        .deptId(user.getDeptId())
                        .deptName(user.getDeptId() == null ? null : deptNames.get(user.getDeptId()))
                        .build())
                .toList();
    }

    private <E extends CodedEnum> List<OptionVO> options(E[] values) {
        return Arrays.stream(values).map(value -> new OptionVO(value.getCode(), value.getLabel())).toList();
    }
}
