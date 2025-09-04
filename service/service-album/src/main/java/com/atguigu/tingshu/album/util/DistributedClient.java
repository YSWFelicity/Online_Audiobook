package com.atguigu.tingshu.album.util;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class DistributedClient {

    @Autowired
    private RedisTemplate redisTemplate;

    private String uuid;

    public DistributedClient() {
        this.uuid = UUID.randomUUID().toString();
    }

    public RedisDistributedLock getRedisLock(String lockName){
        return new RedisDistributedLock(redisTemplate, lockName, this.uuid + Thread.currentThread().getId());
    }
}