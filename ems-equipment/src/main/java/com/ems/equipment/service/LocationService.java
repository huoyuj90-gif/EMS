package com.ems.equipment.service;

import com.ems.equipment.dto.LocationDTO;
import com.ems.equipment.vo.LocationNodeVO;

import java.util.List;

/**
 * 位置树（《03》4.1）。三级结构：厂区 → 车间 → 产线；设备只挂产线。
 */
public interface LocationService {

    List<LocationNodeVO> tree();

    LocationNodeVO create(LocationDTO dto);

    LocationNodeVO update(Long id, LocationDTO dto);

    void delete(Long id);
}
