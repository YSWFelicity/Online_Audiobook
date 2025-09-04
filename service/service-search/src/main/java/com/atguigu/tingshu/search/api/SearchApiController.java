package com.atguigu.tingshu.search.api;

import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.query.search.AlbumIndexQuery;
import com.atguigu.tingshu.search.service.SearchService;
import com.atguigu.tingshu.vo.search.AlbumInfoIndexVo;
import com.atguigu.tingshu.vo.search.AlbumSearchResponseVo;
import com.atguigu.tingshu.vo.search.HotModuleVo;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.management.relation.RelationSupport;
import java.util.List;

@Tag(name = "搜索专辑管理")
@RestController
@RequestMapping("api/search/albumInfo")
@SuppressWarnings({"unchecked", "rawtypes"})
public class SearchApiController {

    @Autowired
    private SearchService searchService;

    @GetMapping("channel/{category1Id}")
    public Result<List<HotModuleVo>> channel(@PathVariable Long category1Id){
        List<HotModuleVo> hotModuleVos = this.searchService.channel(category1Id);
        return Result.ok(hotModuleVos);
    }

    @PostMapping
    public Result<AlbumSearchResponseVo> search(@RequestBody AlbumIndexQuery query){
        AlbumSearchResponseVo responseVo = this.searchService.search(query);
        return Result.ok(responseVo);
    }

    @GetMapping("completeSuggest/{keyword}")
    public Result<List<String>> completeSuggest(@PathVariable String keyword){
        List<String> suggesters = this.searchService.completeSuggest(keyword);
        return Result.ok(suggesters);
    }

    @GetMapping("findRankingList/{category1Id}/{type}")
    public Result<List<AlbumInfoIndexVo>> findRankingList(
            @PathVariable Long category1Id,
            @PathVariable String type
    ){
        List<AlbumInfoIndexVo> albumInfoIndexVos = this.searchService.findRankingList(category1Id, type);
        return Result.ok(albumInfoIndexVos);
    }

    @PostMapping("syncStatDataToEs")
    public Result syncStatDataToEs() throws InterruptedException {
        this.searchService.syncStatDataToEs();
        return Result.ok();
    }
}

