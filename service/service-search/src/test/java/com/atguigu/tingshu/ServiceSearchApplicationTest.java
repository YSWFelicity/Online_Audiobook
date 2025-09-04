package com.atguigu.tingshu;

import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.album.client.CategoryFeignClient;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.common.util.PinYinUtils;
import com.atguigu.tingshu.model.album.AlbumAttributeValue;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.BaseCategoryView;
import com.atguigu.tingshu.model.search.AlbumInfoIndex;
import com.atguigu.tingshu.model.search.AttributeValueIndex;
import com.atguigu.tingshu.model.search.SuggestIndex;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.data.elasticsearch.core.suggest.Completion;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ServiceSearchApplicationTest {

    @Autowired
    private ElasticsearchTemplate elasticsearchTemplate;

    @Resource
    private AlbumInfoFeignClient albumInfoFeignClient;

    @Resource
    private UserInfoFeignClient userInfoFeignClient;

    @Resource
    private CategoryFeignClient categoryFeignClient;

    @Test
    void importData(){
        // 如果索引库不存在，则创建索引库并声明映射
        IndexOperations indexOps = this.elasticsearchTemplate.indexOps(AlbumInfoIndex.class);
        if (!indexOps.exists()) {
            indexOps.create();
            indexOps.putMapping();
        }

        // 创建提示词库
        IndexOperations suggestOps = this.elasticsearchTemplate.indexOps(SuggestIndex.class);
        if (!suggestOps.exists()) {
            suggestOps.create();
            suggestOps.putMapping();
        }

        // 数据导入
        Integer pageNum = 1;
        Integer pageSize = 100;

        do {
            // 分批查询专辑
            Result<List<AlbumInfo>> albumResult = this.albumInfoFeignClient.findAlbumPage(pageNum, pageSize);
            Assert.notNull(albumResult, "数据导入时，获取专辑信息失败！"); // 等价于 判断后抛出异常
            List<AlbumInfo> albumInfos = albumResult.getData();
            // 为空则说明没有数据了，直接结束了
            if (CollectionUtils.isEmpty(albumInfos)){
                return;
            }

            // 遍历专辑信息的集合 转化成 AlbumInfoIndex对象 存放到es
            albumInfos.forEach(albumInfo -> {
                AlbumInfoIndex albumInfoIndex = new AlbumInfoIndex();
                // 把专辑信息中的数据复制到index对象
                BeanUtils.copyProperties(albumInfo, albumInfoIndex);

                // 查询主播获取主播信息
                Result<UserInfoVo> userInfoVoResult = this.userInfoFeignClient.getUserById(albumInfo.getUserId());
                Assert.notNull(userInfoVoResult, "数据导入时，获取主播信息失败！");
                UserInfoVo userInfoVo = userInfoVoResult.getData();
                if (userInfoVo != null){
                    albumInfoIndex.setAnnouncerId(userInfoVo.getId());
                    albumInfoIndex.setAnnouncerName(userInfoVo.getNickname());
                }

                // 根据三级分类id查询一二三级分类
                Result<BaseCategoryView> categoryResult = this.categoryFeignClient.getAllLevelCategories(albumInfo.getCategory3Id());
                Assert.notNull(categoryResult, "数据导入时，获取分类信息失败！");
                BaseCategoryView baseCategoryView = categoryResult.getData();
                if (baseCategoryView != null) {
                    albumInfoIndex.setCategory1Id(baseCategoryView.getCategory1Id());
                    albumInfoIndex.setCategory2Id(baseCategoryView.getCategory2Id());
                }

                // 查询专辑统计信息
//                Result<AlbumStatVo> albumStatesResult = this.albumInfoFeignClient.getAlbumStates(albumInfo.getId());
//                Assert.notNull(albumStatesResult, "数据导入时，获取专辑统计信息失败！");
//                AlbumStatVo albumStatVo = albumStatesResult.getData();
//                if (albumStatVo != null) {
//                    BeanUtils.copyProperties(albumStatVo, albumInfoIndex);
//                }
                // 假数据：
                int playNum = (new Random().nextInt(100) + 1) * 10000;
                albumInfoIndex.setPlayStatNum(playNum);
                int subscribeNum = (new Random().nextInt(100) + 1) * 10000;
                albumInfoIndex.setSubscribeStatNum(subscribeNum);
                int buyNum = (new Random().nextInt(100) + 1) * 10000;
                albumInfoIndex.setBuyStatNum(buyNum);
                int commentNum = (new Random().nextInt(100) + 1) * 10000;
                albumInfoIndex.setCommentStatNum(commentNum);
                // 热度
                albumInfoIndex.setHotScore(playNum * 0.1 + commentNum * 0.2 + subscribeNum * 0.3 + buyNum * 0.4);

                // 标签
                Result<List<AlbumAttributeValue>> albumAttributeValueResult = this.albumInfoFeignClient.getAlbumAttributeValue(albumInfo.getId());
                Assert.notNull(albumAttributeValueResult, "数据导入时，获取标签及值失败！");
                List<AlbumAttributeValue> albumAttributeValues = albumAttributeValueResult.getData();
                if (!CollectionUtils.isEmpty(albumAttributeValues)){
                    // 把List<AlbumAttributeValue> 转化成  List<AttributeValueIndex>
                    albumInfoIndex.setAttributeValueIndexList(albumAttributeValues.stream().map(albumAttributeValue -> {
                        AttributeValueIndex attributeValueIndex = new AttributeValueIndex();
                        BeanUtils.copyProperties(albumAttributeValue, attributeValueIndex);
                        return attributeValueIndex;
                    }).collect(Collectors.toList()));
                }

                // 索引库数据保存
                this.elasticsearchTemplate.save(albumInfoIndex);

                // 把专辑对象转化成提示词库对象
                if (StringUtils.isNotBlank(albumInfo.getAlbumTitle())){
                    SuggestIndex titleSuggestIndex = new SuggestIndex();
                    titleSuggestIndex.setId("album_id_" + albumInfo.getId().toString());
                    titleSuggestIndex.setTitle(albumInfo.getAlbumTitle());
                    titleSuggestIndex.setKeyword(new Completion(Arrays.asList(albumInfo.getAlbumTitle())));
                    titleSuggestIndex.setKeywordPinyin(new Completion(Arrays.asList(PinYinUtils.toHanyuPinyin(albumInfo.getAlbumTitle()))));
                    titleSuggestIndex.setKeywordSequence(new Completion(Arrays.asList(PinYinUtils.getFirstLetter(albumInfo.getAlbumTitle()))));
                    // 标题提示词库保存
                    this.elasticsearchTemplate.save(titleSuggestIndex);
                }

                // 把专辑对象转化成简介提示词库对象
                if (StringUtils.isNotBlank(albumInfo.getAlbumIntro())){
                    SuggestIndex introSuggestIndex = new SuggestIndex();
                    introSuggestIndex.setId("album_intro_" + albumInfo.getId().toString());
                    introSuggestIndex.setTitle(albumInfo.getAlbumIntro());
                    introSuggestIndex.setKeyword(new Completion(Arrays.asList(albumInfo.getAlbumIntro())));
                    introSuggestIndex.setKeywordPinyin(new Completion(Arrays.asList(PinYinUtils.toHanyuPinyin(albumInfo.getAlbumIntro()))));
                    introSuggestIndex.setKeywordSequence(new Completion(Arrays.asList(PinYinUtils.getFirstLetter(albumInfo.getAlbumIntro()))));
                    // 简介提示词库保存
                    this.elasticsearchTemplate.save(introSuggestIndex);
                }

                // 把专辑对象转化成简介提示词库对象
                if (userInfoVo != null){
                    SuggestIndex annoncerSuggestIndex = new SuggestIndex();
                    annoncerSuggestIndex.setId("user_id_" + userInfoVo.getId().toString());
                    annoncerSuggestIndex.setTitle(userInfoVo.getNickname());
                    annoncerSuggestIndex.setKeyword(new Completion(Arrays.asList(userInfoVo.getNickname())));
                    annoncerSuggestIndex.setKeywordPinyin(new Completion(Arrays.asList(PinYinUtils.toHanyuPinyin(userInfoVo.getNickname()))));
                    annoncerSuggestIndex.setKeywordSequence(new Completion(Arrays.asList(PinYinUtils.getFirstLetter(userInfoVo.getNickname()))));
                    // 主播提示词库保存
                    this.elasticsearchTemplate.save(annoncerSuggestIndex);
                }
            });
            // 批量保存到es
//            this.elasticsearchTemplate.save(albumInfoIndexList);

            // 下一页
            pageNum++;
            pageSize = albumInfos.size();
        } while(pageSize == 100); // 继续循环条件
    }

}
