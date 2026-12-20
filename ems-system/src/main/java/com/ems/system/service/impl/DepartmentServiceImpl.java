package com.ems.system.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import com.ems.common.spi.DeptReferenceGuard;
import com.ems.system.dto.DepartmentDTO;
import com.ems.system.entity.SysDepartment;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysDepartmentMapper;
import com.ems.system.mapper.SysUserMapper;
import com.ems.system.service.DepartmentService;
import com.ems.system.vo.DepartmentVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 车间管理实现。删除保护：车间下有用户或设备时拒绝（设备由 ems-equipment 的 guard 判定）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DepartmentServiceImpl implements DepartmentService {

    private final SysDepartmentMapper departmentMapper;
    private final SysUserMapper userMapper;
    private final List<DeptReferenceGuard> referenceGuards;

    @Override
    public List<DepartmentVO> list() {
        return departmentMapper.selectList(Wrappers.<SysDepartment>lambdaQuery()
                        .orderByAsc(SysDepartment::getSortOrder)
                        .orderByAsc(SysDepartment::getId))
                .stream()
                .map(this::toVO)
                .toList();
    }

    @Override
    @Transactional
    public DepartmentVO create(DepartmentDTO dto) {
        String code = StringUtils.hasText(dto.getCode()) ? dto.getCode().trim().toUpperCase() : null;
        if (code == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "车间编码不能为空");
        }
        if (countByCode(code) > 0) {
            throw new BizException(ErrorCode.CONFLICT, "车间编码已存在：" + code);
        }
        SysDepartment dept = new SysDepartment();
        dept.setName(dto.getName().trim());
        dept.setCode(code);
        dept.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        dept.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        dept.setDeleted(0);
        try {
            departmentMapper.insert(dept);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.CONFLICT, "车间编码已存在（含已删除车间占用的编码）：" + code);
        }
        log.info("[dept] 新增车间 {} {} {}", dept.getId(), code, dept.getName());
        return toVO(dept);
    }

    @Override
    @Transactional
    public DepartmentVO update(Long id, DepartmentDTO dto) {
        SysDepartment existing = requireDept(id);
        // 编码是设备与报表的关联依据，创建后不可变更
        departmentMapper.update(null, Wrappers.<SysDepartment>lambdaUpdate()
                .eq(SysDepartment::getId, id)
                .set(SysDepartment::getName, dto.getName().trim())
                .set(SysDepartment::getSortOrder, dto.getSortOrder() == null ? existing.getSortOrder() : dto.getSortOrder())
                .set(SysDepartment::getStatus, dto.getStatus() == null ? existing.getStatus() : dto.getStatus()));
        log.info("[dept] 修改车间 {} {}", id, dto.getName());
        return toVO(requireDept(id));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireDept(id);
        long userCount = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getDeptId, id));
        if (userCount > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "该车间下还有 " + userCount + " 个用户，请先调整用户所属车间");
        }
        referenceGuards.forEach(guard -> guard.ensureDeletable(id));
        departmentMapper.deleteById(id);
        log.info("[dept] 逻辑删除车间 {}", id);
    }

    private SysDepartment requireDept(Long id) {
        SysDepartment dept = departmentMapper.selectById(id);
        if (dept == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "车间不存在");
        }
        return dept;
    }

    private long countByCode(String code) {
        return departmentMapper.selectCount(Wrappers.<SysDepartment>lambdaQuery().eq(SysDepartment::getCode, code));
    }

    private DepartmentVO toVO(SysDepartment dept) {
        long userCount = userMapper.selectCount(Wrappers.<SysUser>lambdaQuery().eq(SysUser::getDeptId, dept.getId()));
        return DepartmentVO.builder()
                .id(dept.getId())
                .name(dept.getName())
                .code(dept.getCode())
                .sortOrder(dept.getSortOrder())
                .status(dept.getStatus())
                .userCount(userCount)
                .createdAt(dept.getCreatedAt())
                .build();
    }
}
