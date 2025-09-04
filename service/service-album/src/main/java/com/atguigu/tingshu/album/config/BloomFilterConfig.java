package com.atguigu.tingshu.album.config;

import com.atguigu.tingshu.album.mapper.AlbumInfoMapper;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.PostConstruct;
import org.redisson.api.RBloomFilter;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.CollectionUtils;

import java.util.List;
import java.util.stream.Collectors;

@Configuration
public class BloomFilterConfig {

    @Autowired
    private RedissonClient redissonClient;

    @Autowired
    private AlbumInfoMapper albumInfoMapper;

    @PostConstruct
    public void init(){
        RBloomFilter<String> bloomFilter = this.redissonClient
                .getBloomFilter(RedisConstant.ALBUM_BLOOM_FILTER);
        bloomFilter.tryInit(200000, 0.03);
        // 查询所有的专辑数据放入布隆过滤器
        List<AlbumInfo> albumInfos = this.albumInfoMapper
                .selectList(new LambdaQueryWrapper<AlbumInfo>().eq(AlbumInfo::getIsOpen, "1"));
        if (CollectionUtils.isEmpty(albumInfos)){
            return ;
        }
        // 遍历专辑信息放入布隆过滤器
        bloomFilter.add(albumInfos.stream().map(albumInfo ->
                RedisConstant.ALBUM_INFO_PREFIX + albumInfo.getId()).collect(Collectors.toList()));

        // TODO: 声音数据
        // TODO: 分类数据
    }
}
