package com.atguigu.tingshu.order.template;

import com.atguigu.tingshu.common.constant.SystemConstant;

public enum OrderConfirmType {

    ORDER_ALBUM(SystemConstant.ORDER_ITEM_TYPE_ALBUM, "专辑订单"),
    ORDER_TRACK(SystemConstant.ORDER_ITEM_TYPE_TRACK, "声音订单"),
    ORDER_VIP(SystemConstant.ORDER_ITEM_TYPE_VIP, "vip订单"),
    ;

    public String type;
    public String desc;

    OrderConfirmType(String type, String desc) {
        this.type = type;
        this.desc = desc;
    }
}