package com.ems.repair.support;

import com.ems.common.enums.EquipmentStatus;
import com.ems.common.enums.OrderType;
import com.ems.common.enums.Priority;
import com.ems.common.enums.RequestStatus;
import com.ems.common.enums.SupplementStatus;
import com.ems.common.enums.WorkOrderAction;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.repair.entity.RpWorkOrder;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 报修 / 工单域的纯函数工具：枚举标签、照片 JSON、超时判定。集中一处避免前端与后端各自硬编码。
 */
public final class RepairSupport {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Duration OVERDUE_THRESHOLD = Duration.ofHours(2);

    private RepairSupport() {
    }

    public static String toPhotosJson(List<String> photos) {
        if (photos == null || photos.isEmpty()) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(photos);
        } catch (Exception ex) {
            throw new IllegalStateException("照片序列化失败", ex);
        }
    }

    public static List<String> parsePhotos(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return MAPPER.readValue(json, new TypeReference<List<String>>() {
            });
        } catch (Exception ex) {
            return List.of();
        }
    }

    public static String statusLabel(String code) {
        for (WorkOrderStatus status : WorkOrderStatus.values()) {
            if (status.name().equals(code)) {
                return status.getLabel();
            }
        }
        return code;
    }

    public static String equipmentStatusLabel(String code) {
        for (EquipmentStatus status : EquipmentStatus.values()) {
            if (status.name().equals(code)) {
                return status.getLabel();
            }
        }
        return code;
    }

    public static String priorityLabel(String code) {        for (Priority priority : Priority.values()) {
            if (priority.name().equals(code)) {
                return priority.getLabel();
            }
        }
        return code;
    }

    public static String orderTypeLabel(String code) {
        for (OrderType type : OrderType.values()) {
            if (type.name().equals(code)) {
                return type.getLabel();
            }
        }
        return code;
    }

    public static String requestStatusLabel(String code) {
        for (RequestStatus status : RequestStatus.values()) {
            if (status.name().equals(code)) {
                return status.getLabel();
            }
        }
        return code;
    }

    public static String supplementStatusLabel(String code) {
        for (SupplementStatus status : SupplementStatus.values()) {
            if (status.name().equals(code)) {
                return status.getLabel();
            }
        }
        return code;
    }

    public static String actionLabel(String code) {
        for (WorkOrderAction action : WorkOrderAction.values()) {
            if (action.name().equals(code)) {
                return action.getLabel();
            }
        }
        return code;
    }

    /** 超时：仅 URGENT + ASSIGNED 且派工超过 2 小时（《03》6.1）。 */
    public static boolean overdue(RpWorkOrder order, LocalDateTime now) {
        if (!Priority.URGENT.name().equals(order.getPriority())) {
            return false;
        }
        if (!WorkOrderStatus.ASSIGNED.name().equals(order.getStatus())) {
            return false;
        }
        return order.getAssignedAt() != null
                && Duration.between(order.getAssignedAt(), now).compareTo(OVERDUE_THRESHOLD) > 0;
    }
}
