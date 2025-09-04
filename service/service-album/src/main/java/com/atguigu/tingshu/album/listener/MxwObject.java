package com.atguigu.tingshu.album.listener;

import lombok.Data;

@Data
public class MxwObject {

    private String database;
    private String table;
    private String type;
    private String data; // json字符串 根据Database和table决定反序列化为什么类型
}
