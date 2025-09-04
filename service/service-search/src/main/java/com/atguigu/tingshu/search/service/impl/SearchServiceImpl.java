package com.atguigu.tingshu.search.service.impl;

import co.elastic.clients.elasticsearch.ElasticsearchClient;
import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.SortOrder;
import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import co.elastic.clients.elasticsearch._types.aggregations.Buckets;
import co.elastic.clients.elasticsearch._types.aggregations.LongTermsBucket;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Operator;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import co.elastic.clients.elasticsearch.core.SearchRequest;
import co.elastic.clients.elasticsearch.core.SearchResponse;
import co.elastic.clients.elasticsearch.core.search.CompletionSuggestOption;
import co.elastic.clients.elasticsearch.core.search.Hit;
import co.elastic.clients.elasticsearch.core.search.HitsMetadata;
import co.elastic.clients.elasticsearch.core.search.Suggestion;
import co.elastic.clients.json.JsonData;
import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.album.client.CategoryFeignClient;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.album.BaseCategory3;
import com.atguigu.tingshu.model.search.AlbumInfoIndex;
import com.atguigu.tingshu.model.search.SuggestIndex;
import com.atguigu.tingshu.query.search.AlbumIndexQuery;
import com.atguigu.tingshu.search.service.SearchService;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import com.atguigu.tingshu.vo.search.AlbumInfoIndexVo;
import com.atguigu.tingshu.vo.search.AlbumSearchResponseVo;
import com.atguigu.tingshu.vo.search.HotModuleVo;
import com.google.common.collect.Collections2;
import com.google.common.collect.Lists;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;
import org.springframework.util.CollectionUtils;

import java.io.IOException;
import java.lang.reflect.Field;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;


@Slf4j
@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class SearchServiceImpl implements SearchService {

    @Resource
    private CategoryFeignClient categoryFeignClient;

    @Autowired
    private ElasticsearchClient elasticsearchClient;

    @Resource
    private AlbumInfoFeignClient albumInfoFeignClient;

    @Autowired
    private RedisTemplate redisTemplate;

    @Autowired
    private ExecutorService executorService;

    @Autowired
    private ElasticsearchTemplate elasticsearchTemplate;

    @Override
    public List<HotModuleVo> channel(Long category1Id) {
        List<HotModuleVo> hotModuleVos = new ArrayList<>();

        try {
            // 根据一级分类查询置顶的三级分类
            Result<List<BaseCategory3>> topBaseCategory3Result = this.categoryFeignClient.findTopBaseCategory3(category1Id);
            Assert.notNull(topBaseCategory3Result, "查询首页热门频道数据时，获取置顶的三级分类失败！");
            List<BaseCategory3> baseCategory3s = topBaseCategory3Result.getData();
            Assert.notNull(baseCategory3s, "查询首页热门频道数据时，没有获取到置顶的三级分类！");

            // 为了方便根据三级分类id获取三级分类，转化成map<id, category>集合
            Map<Long, BaseCategory3> category3Map = baseCategory3s.stream().collect(Collectors.toMap(BaseCategory3::getId, baseCategory3 -> baseCategory3));

            // 获取置顶的三级分类id集合
            List<FieldValue> category3Ids = baseCategory3s.stream().map(baseCategory3 -> FieldValue.of(baseCategory3.getId())).collect(Collectors.toList());

            // 实现DSL语句，进而获取搜索结果集
            SearchRequest request = SearchRequest.of(s -> s
                    .index("albuminfo")
                    .size(0)
                    .query(q -> q.terms(t -> t.field("category3Id").terms(ts -> ts.value(category3Ids))))
                    .aggregations("category3IdAgg", a -> a.terms(t -> t.field("category3Id"))
                            .aggregations("topHot", sa -> sa.topHits(t -> t
                                    .size(6)
                                    .sort(st -> st.field(f -> f.field("hotScore").order(SortOrder.Desc))))))
            );
            SearchResponse<AlbumInfoIndex> response = this.elasticsearchClient.search(request, AlbumInfoIndex.class);

            // 解析结果集
            Aggregate aggregate = response.aggregations().get("category3IdAgg");
            List<LongTermsBucket> buckets = aggregate.lterms().buckets().array();
            if (CollectionUtils.isEmpty(buckets)) {
                return hotModuleVos;
            }
            // 把bucket集合转化成hotModuleVo
            return buckets.stream().map(bucket -> {
                HotModuleVo hotModuleVo = new HotModuleVo();

                // 获取三级分类
                hotModuleVo.setBaseCategory3(category3Map.get(bucket.key()));
                // 获取三级分类下的专辑数据
                Aggregate sugAgg = bucket.aggregations().get("topHot");
                HitsMetadata<JsonData> hits = sugAgg.topHits().hits();
                if (hits != null) {
                    List<Hit<JsonData>> hitList = hits.hits();
                    // 把hitList集合转化成专辑集合
                    hotModuleVo.setList(hitList.stream().map(hit -> hit.source().to(AlbumInfoIndex.class)).collect(Collectors.toList()));
                }

                return hotModuleVo;
            }).collect(Collectors.toList());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public AlbumSearchResponseVo search(AlbumIndexQuery query) {

        try {
            SearchResponse<AlbumInfoIndex> response = this.elasticsearchClient.search(this.buildDsl(query), AlbumInfoIndex.class);
            AlbumSearchResponseVo responseVo = this.parseResult(response);
            long totalPage = responseVo.getTotal() / query.getPageSize();
            responseVo.setTotalPages(responseVo.getTotal() % query.getPageNo() == 0 ? totalPage : totalPage + 1);
            responseVo.setPageSize(query.getPageSize());
            responseVo.setPageNo(query.getPageNo());
            return responseVo;
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public List<String> completeSuggest(String keyword) {
        // 为了去重，这里使用set集合
        Set<String> suggesters = new HashSet<>();
        try {
            SearchRequest request = SearchRequest.of(s -> s
                    .index("suggestinfo")
                    .suggest(sg -> sg
                            .suggesters("keywordSuggester", sgs -> sgs
                                    .prefix(keyword)
                                    .completion(c -> c
                                            .field("keyword")
                                            .size(10)
                                            .skipDuplicates(true)))
                            .suggesters("keywordPinYinSuggester", sgs -> sgs
                                    .prefix(keyword)
                                    .completion(c -> c
                                            .field("keywordPinyin")
                                            .size(10)
                                            .skipDuplicates(true)))
                            .suggesters("keywordSequenceSuggester", sgs -> sgs
                                    .prefix(keyword)
                                    .completion(c -> c
                                            .field("keywordSequence")
                                            .size(10)
                                            .skipDuplicates(true)))));
            System.out.println(request);
            SearchResponse<SuggestIndex> response = this.elasticsearchClient.search(request, SuggestIndex.class);
            System.out.println(response);

            // suggest 响应结果集，进行解析
            Map<String, List<Suggestion<SuggestIndex>>> suggest = response.suggest();
            // 解析中文提示词
            List<Suggestion<SuggestIndex>> keywordSuggestions = suggest.get("keywordSuggester");
            List<CompletionSuggestOption<SuggestIndex>> keywordOptions = keywordSuggestions.get(0).completion().options();
            List<String> keywords = keywordOptions.stream().map(option -> option.source().getTitle()).collect(Collectors.toList());
            suggesters.addAll(keywords);
            // 解析拼音提示词
            List<Suggestion<SuggestIndex>> pinYinSuggestions = suggest.get("keywordPinYinSuggester");
            List<CompletionSuggestOption<SuggestIndex>> pinYinOptions = pinYinSuggestions.get(0).completion().options();
            List<String> pinYins = pinYinOptions.stream().map(option -> option.source().getTitle()).collect(Collectors.toList());
            suggesters.addAll(pinYins);
            // 解析首字母提示词
            List<Suggestion<SuggestIndex>> sequenceSuggestions = suggest.get("keywordSequenceSuggester");
            List<CompletionSuggestOption<SuggestIndex>> sequenceOptions = sequenceSuggestions.get(0).completion().options();
            List<String> sequences = sequenceOptions.stream().map(option -> option.source().getTitle()).collect(Collectors.toList());
            suggesters.addAll(sequences);

            // 判断提示词是否满足了10条，如果满足则直接返回
            if (suggesters.size() >= 10) {
                return new ArrayList<>(suggesters);
            }

            // 如果不足10条则以现有的提示词进行搜索
            String matches = StringUtils.join(suggesters, " ");
            SearchResponse<AlbumInfoIndex> searchResponse = this.elasticsearchClient.search(s -> s
                    .index("albuminfo")
                    .query(q -> q
                            .multiMatch(m -> m
                                    .query(matches)
                                    .fields("albumTitle", "albumIntro", "announcerName"))), AlbumInfoIndex.class);
            List<Hit<AlbumInfoIndex>> hitList = searchResponse.hits().hits();
            hitList.forEach(hit -> {
                if (suggesters.size() >= 10) { // 如果满足了10条则直接返回
                    return;
                }
                suggesters.add(hit.source().getAlbumTitle());
            });

            return new ArrayList<>(suggesters);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public List<AlbumInfoIndexVo> findRankingList(Long category1Id, String type) {

        try {
            SearchResponse<AlbumInfoIndex> response = this.elasticsearchClient.search(s -> s
                            .index("albuminfo")
                            .query(q -> q.term(t -> t.field("category1Id").value(category1Id)))
                            .sort(st -> st.field(f -> f.field(type).order(SortOrder.Desc)))
                            .size(20),
                    AlbumInfoIndex.class);

            List<Hit<AlbumInfoIndex>> hitList = response.hits().hits();
            return hitList.stream().map(hit -> {
                AlbumInfoIndex albumInfoIndex = hit.source();
                AlbumInfoIndexVo albumInfoIndexVo = new AlbumInfoIndexVo();
                BeanUtils.copyProperties(albumInfoIndex, albumInfoIndexVo);
                return albumInfoIndexVo;
            }).collect(Collectors.toList());
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public void syncStatDataToEs() throws InterruptedException {
        // 上一次的截止时间 作为 本次任务的起始时间
        String startTime = (String) this.redisTemplate.opsForValue().get(RedisConstant.ALBUM_STAT_ENDTIME);
        if (StringUtils.isBlank(startTime)){
            // 取一个默认值
            startTime = "2024-04-01 00:00:00";
        }
        // 截止时间：缓存到redis作为下一次定时任务的起始时间
        String endTime = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
        this.redisTemplate.opsForValue().set(RedisConstant.ALBUM_STAT_ENDTIME, endTime);

        // 根据起始时间 + 截止时间 查询统计信息发生变化的专辑ids
        Result<List<Long>> result = this.albumInfoFeignClient.getChangedStats(startTime, endTime);
        Assert.notNull(result, "同步统计信息时，获取统计信息变化的专辑id集合失败！");
        List<Long> albumIds = result.getData();
        // 如果没有变化的则直接结束
        if (CollectionUtils.isEmpty(albumIds)){
            return ;
        }

        // 在统计周期之内，可能有大量的专辑统计信息发生时变化，对服务器产生较大的压力。对albumIds进行拆分使用多线程处理
        List<List<Long>> albumIdsList = Lists.partition(albumIds, 1000);

        // 使用倒计数器保证异步任务都执行完成，接口才能结束
        CountDownLatch countDownLatch = new CountDownLatch(albumIdsList.size());

        albumIdsList.forEach(minAlbumIds -> {
            executorService.execute(() -> {
                // 根据专辑ids查询统计信息
                Result<List<AlbumStatVo>> albumStatResult = this.albumInfoFeignClient.getAlbumStateByAlbumIds(minAlbumIds);
                Assert.notNull(albumStatResult, "同步统计信息时，获取专辑统计信息失败！");
                List<AlbumStatVo> albumStatVos = albumStatResult.getData();

                // 同步到es中
                albumStatVos.forEach(albumStatVo -> {
                    AlbumInfoIndex albumInfoIndex = new AlbumInfoIndex();
                    BeanUtils.copyProperties(albumStatVo, albumInfoIndex);
                    albumInfoIndex.setId(albumStatVo.getAlbumId());
                    this.elasticsearchTemplate.update(albumInfoIndex);
                });
                // 减1操作
                countDownLatch.countDown();
            });
        });
        // 减为0时，这个接口才能结束
        countDownLatch.await();
    }

    public static void main(String[] args) {

        System.out.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
    }

    private SearchRequest buildDsl(AlbumIndexQuery albumIndexQuery) {
        SearchRequest.Builder requestBuilder = new SearchRequest.Builder();
        requestBuilder.index("albuminfo");
        // 构建request对象，设置了搜索索引库
        Query.Builder queryBuilder = new Query.Builder();
        // 布尔查询构建器
        BoolQuery.Builder boolQueryBuilder = new BoolQuery.Builder();

        // 获取搜索关键字，如果关键字不为空，则需要multi_match查询
        String keyword = albumIndexQuery.getKeyword();
        if (StringUtils.isNotBlank(keyword)) {
            boolQueryBuilder.must(m -> m
                    .multiMatch(mm -> mm
                            .query(keyword)
                            .fields("albumTitle", "albumIntro", "announcerName")
                            .operator(Operator.And)));
        }

        // 获取三级分类，如果任何一个分类id不为空，都需要该分类的过滤
        Long category1Id = albumIndexQuery.getCategory1Id();
        if (category1Id != null) {
            boolQueryBuilder.filter(f -> f.term(t -> t.field("category1Id").value(category1Id)));
        }
        Long category2Id = albumIndexQuery.getCategory2Id();
        if (category2Id != null) {
            boolQueryBuilder.filter(f -> f.term(t -> t.field("category2Id").value(category2Id)));
        }
        Long category3Id = albumIndexQuery.getCategory3Id();
        if (category3Id != null) {
            boolQueryBuilder.filter(f -> f.term(t -> t.field("category3Id").value(category3Id)));
        }

        // 获取标签过滤条件，如果不为空则需要嵌套过滤
        List<String> attributeList = albumIndexQuery.getAttributeList(); // ["2:3", "3:6"]
        if (!CollectionUtils.isEmpty(attributeList)) {
            // 遍历标签的过滤条件列表，每一个元素就是一个嵌套过滤
            attributeList.forEach(attr -> { // 2:3
                String[] attrAndValue = StringUtils.split(attr, ":");
                if (attrAndValue != null && attrAndValue.length == 2
                        && StringUtils.isNumeric(attrAndValue[0]) && StringUtils.isNumeric(attrAndValue[1])) {
                    boolQueryBuilder.filter(f -> f.nested(n -> n
                                    .path("attributeValueIndexList")
                                    .query(q -> q.bool(b -> b
                                                    .must(m -> m.term(t -> t.field("attributeValueIndexList.attributeId").value(attrAndValue[0])))
                                                    .must(m -> m.term(t -> t.field("attributeValueIndexList.valueId").value(attrAndValue[1])))
                                            )
                                    )
                            )
                    );
                }
            });
        }
        // 通过布尔查询构建器构建出布尔查询放入queryBuilder
        queryBuilder.bool(boolQueryBuilder.build());
//        SearchRequest request = SearchRequest.of(s -> s.index("albuminfo").query(queryBuilder.build()));
        requestBuilder.query(queryBuilder.build());

        // 排序
        String order = albumIndexQuery.getOrder();
        if (StringUtils.isNotBlank(order)) { // 3:desc
            String[] sorts = StringUtils.split(order, ":");
            if (sorts != null && sorts.length == 2
                    && StringUtils.isNumeric(sorts[0]) && Arrays.asList("desc", "asc").contains(sorts[1])) {
                String field = "";
                switch (sorts[0]) {
                    case "1":
                        field = "hotScore";
                        break;
                    case "2":
                        field = "playStatNum";
                        break;
                    case "3":
                        field = "createTime";
                        break;
                }
                String finalField = field;
                requestBuilder.sort(s -> s.field(f -> f.field(finalField).order(StringUtils.equals(sorts[1], "desc") ? SortOrder.Desc : SortOrder.Asc)));
            }
        }

        // 分页
        requestBuilder.from((albumIndexQuery.getPageNo() - 1) * albumIndexQuery.getPageSize());
        requestBuilder.size(albumIndexQuery.getPageSize());

        // 高亮：搜索关键字不为空，才需要高亮
        if (StringUtils.isNotBlank(keyword)) {
            requestBuilder.highlight(h -> h
                    .fields("albumTitle", f -> f
                            .preTags("<font style='color: red;'>")
                            .postTags("</font>"))
                    .fields("albumIntro", f -> f
                            .preTags("<font style='color: red;'>")
                            .postTags("</font>"))
            );
        }

        // 结果集过滤
        requestBuilder.source(s -> s.filter(f -> f.excludes("createTime")));

        SearchRequest request = requestBuilder.build();
        System.out.println(request);
        return request;
    }

    private AlbumSearchResponseVo parseResult(SearchResponse<AlbumInfoIndex> response) {

        AlbumSearchResponseVo responseVo = new AlbumSearchResponseVo();

        // 命中的结果集
        HitsMetadata<AlbumInfoIndex> hits = response.hits();

        // 总记录数
        responseVo.setTotal(hits.total().value());

        // 当前页数据
        List<Hit<AlbumInfoIndex>> hitList = hits.hits();
        if (CollectionUtils.isEmpty(hitList)) {
            return responseVo;
        }
        List<AlbumInfoIndexVo> list = hitList.stream().map(hit -> {
            AlbumInfoIndexVo albumInfoIndexVo = new AlbumInfoIndexVo();
            AlbumInfoIndex albumInfoIndex = hit.source();
            BeanUtils.copyProperties(albumInfoIndex, albumInfoIndexVo);

            // 手动解析高亮结果集
            Map<String, List<String>> highlight = hit.highlight();
            if (CollectionUtils.isEmpty(highlight)) {
                return albumInfoIndexVo;
            }
            List<String> albumTitle = highlight.get("albumTitle");
            if (!CollectionUtils.isEmpty(albumTitle)) {
                albumInfoIndexVo.setAlbumTitle(albumTitle.get(0));
            }
            List<String> albumIntro = highlight.get("albumIntro");
            if (!CollectionUtils.isEmpty(albumIntro)) {
                albumInfoIndexVo.setAlbumIntro(albumIntro.get(0));
            }
            return albumInfoIndexVo;
        }).collect(Collectors.toList());
        responseVo.setList(list);

        return responseVo;
    }
}
