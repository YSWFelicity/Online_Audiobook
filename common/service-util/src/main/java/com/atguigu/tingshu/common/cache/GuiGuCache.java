package com.atguigu.tingshu.common.cache;

import com.atguigu.tingshu.common.constant.RedisConstant;
import org.redisson.api.RBloomFilter;

import java.lang.annotation.*;

@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Inherited
@Documented
public @interface GuiGuCache {

    /**
     * 这里可以指定缓存的前缀
     * 生成的key = prefix + 方法形参列表
     * @return
     */
    String prefix() default "guli:";

    /**
     * 这里可以指定缓存的过期时间，单位：s
     * @return
     */
    long timeout() default RedisConstant.CACHE_TIMEOUT;

    /**
     * 为了防止缓存雪崩，给缓存时间添加随机值，
     * 这里可以指定随机值范围
     * @return
     */
    long random() default RedisConstant.ALBUM_TIMEOUT;

    /**
     * 为了防止缓存击穿，给缓存添加了分布式锁
     * 这里可以指定分布式锁的前缀
     * lockName = lock + 方法形参列表
     * @return
     */
    String lock() default "guli:lock:";

    /**
     * 为了防止缓存穿透，使用布隆过滤器
     * 这里可以指定布隆过滤器的key
     */
    String bfName();
}
