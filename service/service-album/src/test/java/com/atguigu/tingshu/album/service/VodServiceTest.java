package com.atguigu.tingshu.album.service;

import org.junit.jupiter.api.Test;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class VodServiceTest {

    @Autowired
    private VodService vodService;

    @Autowired
    private RedissonClient redissonClient;

    @Test
    void getTrackMediaInfo() {

        System.out.println(this.vodService.getTrackMediaInfo("1253642695527336200"));
    }

    @Test
    void testBf(){
        RBloomFilter<String> bf = this.redissonClient.getBloomFilter("bf");
        bf.tryInit(20L, 0.3);
        bf.add("1");
        bf.add("2");
        bf.add("3");
        bf.add("4");
        bf.add("5");
        bf.add("6");
        bf.add("7");
        System.out.println(bf.contains("1"));
        System.out.println(bf.contains("3"));
        System.out.println(bf.contains("5"));
        System.out.println(bf.contains("7"));
        System.out.println(bf.contains("8"));
        System.out.println(bf.contains("9"));
        System.out.println(bf.contains("10"));
        System.out.println(bf.contains("11"));
        System.out.println(bf.contains("12"));
        System.out.println(bf.contains("13"));
        System.out.println(bf.contains("14"));
        System.out.println(bf.contains("15"));
        System.out.println(bf.contains("16"));
        System.out.println(bf.contains("17"));
        System.out.println(bf.contains("18"));
        System.out.println(bf.contains("19"));
        System.out.println(bf.contains("20"));
        System.out.println(bf.contains("21"));
        System.out.println(bf.contains("22"));
        System.out.println(bf.contains("23"));
        System.out.println(bf.contains("24"));
        System.out.println(bf.contains("25"));
        System.out.println(bf.contains("26"));
        System.out.println(bf.contains("27"));
        System.out.println(bf.contains("28"));
        System.out.println(bf.contains("29"));
        System.out.println(bf.contains("30"));
        System.out.println(bf.contains("31"));
    }
}
