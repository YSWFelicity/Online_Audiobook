package com.atguigu.tingshu.search.service;

import com.atguigu.tingshu.query.search.AlbumIndexQuery;
import com.atguigu.tingshu.vo.search.AlbumInfoIndexVo;
import com.atguigu.tingshu.vo.search.AlbumSearchResponseVo;
import com.atguigu.tingshu.vo.search.HotModuleVo;

import java.util.List;

public interface SearchService {


    List<HotModuleVo> channel(Long category1Id);

    AlbumSearchResponseVo search(AlbumIndexQuery query);

    List<String> completeSuggest(String keyword);

    List<AlbumInfoIndexVo> findRankingList(Long category1Id, String type);

    void syncStatDataToEs() throws InterruptedException;
}
