package com.atguigu.tingshu.live.config;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.model.live.SocketMsg;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.lang.Nullable;

@Configuration
public class RedisListenerConfig {

    @Autowired
    private RedisTemplate redisTemplate;

    @Bean
    public RedisMessageListenerContainer listenerContainer(RedisConnectionFactory connectionFactory){
        RedisMessageListenerContainer listenerContainer = new RedisMessageListenerContainer();
        listenerContainer.setConnectionFactory(connectionFactory);
        // 添加subscribe监听者
        listenerContainer.addMessageListener((Message message, @Nullable byte[] pattern) -> {
            SocketMsg msg = (SocketMsg) this.redisTemplate.getValueSerializer().deserialize(message.getBody());
//            System.out.println(json);
//            SocketMsg msg = JSON.parseObject(json, SocketMsg.class);
            ChatRoomUserContainer.sendMsg(msg);
        }, new ChannelTopic(RedisConstant.LIVE_MESSAGE_CHANNEL));
        return listenerContainer;
    }
}