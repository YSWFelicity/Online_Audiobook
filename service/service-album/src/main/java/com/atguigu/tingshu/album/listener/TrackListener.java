package com.atguigu.tingshu.album.listener;

import com.alibaba.fastjson.JSON;
import com.atguigu.tingshu.album.mapper.AlbumStatMapper;
import com.atguigu.tingshu.album.mapper.TrackStatMapper;
import com.atguigu.tingshu.common.constant.KafkaConstant;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.model.album.AlbumStat;
import com.atguigu.tingshu.model.album.TrackStat;
import com.atguigu.tingshu.vo.album.TrackStatMqVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class TrackListener {

    @Autowired
    private RedisTemplate redisTemplate;

    @Autowired
    private TrackStatMapper trackStatMapper;

    @Autowired
    private AlbumStatMapper albumStatMapper;

    @KafkaListener(topics = KafkaConstant.QUEUE_TRACK_STAT_UPDATE)
    public void updateTrackStat(String msg){
        // 判断消息是否为空
        if (StringUtils.isBlank(msg)){
            return;
        }
        // 反序列化为vo对象
        TrackStatMqVo statMqVo = JSON.parseObject(msg, TrackStatMqVo.class);
        if (statMqVo == null){
            return;
        }
        // 防止重复消费
        String businessNo = statMqVo.getBusinessNo();
        if (!this.redisTemplate.opsForValue().setIfAbsent(RedisConstant.ALBUM_STAT_PREFIX + businessNo, "")){
            // 重复消费则直接结束
            return;
        }
        // 查询声音的统计信息：播放量 收藏量 评论量 点赞量
        Long trackId = statMqVo.getTarckId();
        String statType = statMqVo.getStatType();
        // 查询统计维度
        TrackStat trackStat = this.trackStatMapper.selectOne(new LambdaQueryWrapper<TrackStat>().eq(TrackStat::getTrackId, trackId).eq(TrackStat::getStatType, statType));
        // 统计次数累加1
        trackStat.setStatNum(trackStat.getStatNum() + 1);
        this.trackStatMapper.updateById(trackStat);

        // 专辑统计信息也要进行更新：播放量 评论数
        Long albumId = statMqVo.getAlbumId();
        String albumStatType = null;
        switch (statMqVo.getStatType()){
            case SystemConstant.TRACK_STAT_PLAY:
                albumStatType = SystemConstant.ALBUM_STAT_PLAY;
                break;
            case SystemConstant.TRACK_STAT_COMMENT:
                albumStatType = SystemConstant.ALBUM_STAT_COMMENT;
                break;
        }
        // 更新专辑的统计信息
        if (albumStatType != null){
            AlbumStat albumStat = this.albumStatMapper.selectOne(new LambdaQueryWrapper<AlbumStat>().eq(AlbumStat::getAlbumId, albumId).eq(AlbumStat::getStatType, albumStatType));
            albumStat.setStatNum(albumStat.getStatNum() + 1);
            this.albumStatMapper.updateById(albumStat);
        }
    }
}
