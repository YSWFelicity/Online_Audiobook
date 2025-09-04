package com.atguigu.tingshu.common.cache;

import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Random;
import java.util.concurrent.TimeUnit;

@Aspect
@Component
public class GuiGuCacheAspect {

    @Autowired
    private RedisTemplate redisTemplate;

    @Autowired
    private RedissonClient redissonClient;

    @Around("@annotation(guiGuCache)")
    public Object cache(ProceedingJoinPoint joinPoint, GuiGuCache guiGuCache) throws Throwable {

        // 获取形参列表
        Object[] args = joinPoint.getArgs();
        // 把形参列表拼接成字符串（，）
        String param = StringUtils.join(args, ",");

        // 获取注解中的缓存前缀
        String prefix = guiGuCache.prefix();
        // 组装缓存的key
        String key = prefix + param;
        // 1.先查询缓存，如果缓存命中则直接返回
        Object obj = this.redisTemplate.opsForValue().get(key);
        if (obj != null){
            return obj;
        }

        // 2.为了防止缓存穿透，添加布隆过滤器
        RBloomFilter<String> bf = this.redissonClient.getBloomFilter(guiGuCache.bfName());
        if (!bf.contains(key)) {
            return null;
        }

        // 3.为了防止缓存击穿，添加分布式锁
        RLock lock = this.redissonClient.getLock(guiGuCache.lock() + param);
        lock.lock();

        try {
            // 4.再次查询缓存，如果命中则直接返回
            obj = this.redisTemplate.opsForValue().get(key);
            if (obj != null){
                return obj;
            }

            // 5.手动执行目标方法，从数据库获取数据
            obj = joinPoint.proceed(args);

            // 6.放入缓存
            long timeout = guiGuCache.timeout() + new Random().nextLong(guiGuCache.random());
            this.redisTemplate.opsForValue().set(key, obj, timeout, TimeUnit.SECONDS);

            return obj;
        } finally {
            // 7.解锁
            lock.unlock();
        }
    }

    public static void main(String[] args) {
        System.out.println(new Random().nextLong(100L));
    }
}