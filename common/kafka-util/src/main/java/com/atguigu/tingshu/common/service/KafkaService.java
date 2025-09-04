package com.atguigu.tingshu.common.service;

import jakarta.websocket.SendResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.CompletableFuture;

@Service
public class KafkaService {

    private static final Logger logger = LoggerFactory.getLogger(KafkaService.class);

    @Autowired
    private KafkaTemplate kafkaTemplate;

    public void sendMsg(String topic, String msg){
        this.sendMsg(topic, null, null, msg);
    }

    public void sendMsg(String topic, Integer partition, String key, String msg){
        CompletableFuture<SendResult> future = this.kafkaTemplate.send(topic, partition, key, msg);
        future.whenCompleteAsync((result, ex)->{
            if(ex != null){
                logger.error("生产者发送消息失败! 原因: {}", ex.getMessage());
            }
        });
    }
}
