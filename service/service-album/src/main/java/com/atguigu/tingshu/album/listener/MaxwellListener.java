package com.atguigu.tingshu.album.listener;

import com.alibaba.fastjson.JSON;
import org.apache.commons.lang3.StringUtils;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class MaxwellListener {

    @KafkaListener(topics = "maxwell")
    public void syncData(String json){
        if (StringUtils.isBlank(json)){
            return;
        }

        // 反序列化
        MxwObject mxwObject = JSON.parseObject(json, MxwObject.class);
        // TODO：一大堆判断 同步数据到redis或者es
    }
}
