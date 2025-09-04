package com.atguigu.tingshu.album.util;

import org.jetbrains.annotations.NotNull;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Arrays;
import java.util.Timer;
import java.util.TimerTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;

public class RedisDistributedLock implements Lock {

    @Autowired
    private RedisTemplate redisTemplate;

    private String lockName;
    private String uuid;
    private Integer expire = 30;
    private long startTime = 0L; // 获取锁的起始时间

    public RedisDistributedLock(RedisTemplate redisTemplate, String lockName, String uuid, Integer expire) {
        this.redisTemplate = redisTemplate;
        this.lockName = lockName;
        this.uuid = uuid;
        this.expire = expire;
    }

    public RedisDistributedLock(RedisTemplate redisTemplate, String lockName, String uuid) {
        this.redisTemplate = redisTemplate;
        this.lockName = lockName;
        this.uuid = uuid;
    }

    @Override
    public void lock() {
        this.tryLock();
    }

    @Override
    public void lockInterruptibly() throws InterruptedException {

    }

    @Override
    public boolean tryLock() {
        try {
            return this.tryLock(-1, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public boolean tryLock(long time, @NotNull TimeUnit unit) throws InterruptedException {
        if (time != -1 || time > 0){ // 如果不等于-1，说明需要考虑获取锁是否超时
            if (startTime == 0L){ // 说明是第一次调用tryLock方法获取锁，不是自旋调用，此时给起始时间进行赋值
                startTime = System.currentTimeMillis();
            }
            // 系统当前时间 - 获取锁的起始时间 > time(毫秒级别)
            long millis = unit.toMillis(time); // 转化成毫秒级别
            if (System.currentTimeMillis() - startTime > millis){
                throw new IllegalMonitorStateException("获取锁超时！");
            }
        }

        String script = "if redis.call('exists', KEYS[1]) == 0 or redis.call('hexists', KEYS[1], ARGV[1]) == 1 " +
                "then " +
                "   redis.call('hincrby', KEYS[1], ARGV[1], 1) " +
                "   redis.call('expire', KEYS[1], ARGV[2]) " +
                "   return 1 " +
                "else " +
                "   return 0 " +
                "end";
        Boolean flag = (Boolean)this.redisTemplate.execute(new DefaultRedisScript(script, Boolean.class), Arrays.asList(lockName), uuid, expire);
        if (!flag){
            // 获取锁失败重试
            Thread.sleep(50);
            this.tryLock(time, TimeUnit.SECONDS);
        }

        // 加锁成功之后，返回之前，开启定时器自动续期
        this.renewExpiration();

        // 获取锁成功，返回true
        return true;
    }

    @Override
    public void unlock() {
        String script = "if redis.call('hexists', KEYS[1], ARGV[1]) == 0 " +
                "then " +
                "   return nil " +
                "elseif redis.call('hincrby', KEYS[1], ARGV[1], -1) == 0 " +
                "then " +
                "   return redis.call('del', KEYS[1]) " +
                "else " +
                "   return 0 " +
                "end";
        // returnTyp 不能使用布尔，因为nil和0在java中都是false
        Long flag = (Long)this.redisTemplate.execute(new DefaultRedisScript(script, Long.class), Arrays.asList(lockName), uuid);
        if (flag == null){
            throw new IllegalMonitorStateException("你要释放锁不存在！");
        } else if (flag == 1){ // 释放锁成功
            // 取消自定续期
        }
    }

    private void renewExpiration(){
        String script = "if redis.call('hexists', KEYS[1], ARGV[1]) == 1 " +
                "then " +
                "   return redis.call('expire', KEYS[1], ARGV[2]) " +
                "else " +
                "   return 0 " +
                "end";
        new Timer().schedule(new TimerTask() {
            @Override
            public void run() {
                Boolean flag = (Boolean)redisTemplate.execute(new DefaultRedisScript(script, Boolean.class), Arrays.asList(lockName), uuid, expire);
                if (flag){
                    // 如果这一次续期成功，说明该锁没有释放，可能就需要下一个周期的续期。直至有一次续期失败了
                    renewExpiration();
                }
            }
        }, expire * 1000 / 3);
    }

    @NotNull
    @Override
    public Condition newCondition() {
        return null;
    }

    public static void main(String[] args) {
        System.out.println("初始时间：" + System.currentTimeMillis());
        new Timer().schedule(new TimerTask() {
            @Override
            public void run() {
                System.out.println("执行时间：" + System.currentTimeMillis());
            }
        }, 5000, 10000);

//        ScheduledExecutorService executorService = Executors.newScheduledThreadPool(3);
//        System.out.println("初始时间：" + System.currentTimeMillis());
//        executorService.scheduleAtFixedRate(() -> {
//            System.out.println("执行时间：" + System.currentTimeMillis());
//        }, 5, 10, TimeUnit.SECONDS);
    }
}
