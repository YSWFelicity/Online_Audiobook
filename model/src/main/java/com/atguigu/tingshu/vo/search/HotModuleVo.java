package com.atguigu.tingshu.vo.search;

import com.atguigu.tingshu.model.album.BaseCategory3;
import com.atguigu.tingshu.model.search.AlbumInfoIndex;
import lombok.Data;

import java.util.List;

@Data
public class HotModuleVo {

    private BaseCategory3 baseCategory3;

    private List<AlbumInfoIndex> list;
}
