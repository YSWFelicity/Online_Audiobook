package com.atguigu.tingshu.album.service.impl;

import com.alibaba.fastjson.JSONObject;
import com.atguigu.tingshu.album.mapper.*;
import com.atguigu.tingshu.album.service.BaseCategoryService;
import com.atguigu.tingshu.model.album.*;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class BaseCategoryServiceImpl extends ServiceImpl<BaseCategory1Mapper, BaseCategory1> implements BaseCategoryService {

	@Autowired
	private BaseCategory1Mapper baseCategory1Mapper;

	@Autowired
	private BaseCategory2Mapper baseCategory2Mapper;

	@Autowired
	private BaseCategory3Mapper baseCategory3Mapper;

	@Autowired
	private BaseAttributeMapper baseAttributeMapper;

	@Autowired
	private BaseCategoryViewMapper baseCategoryViewMapper;

	@Override
	public List<JSONObject> getBaseCategoryList() {

		List<JSONObject> jsonObjects = new ArrayList<>();

		// 一次性查询出所有的一二三级分类
		List<BaseCategoryView> baseCategoryViews = this.baseCategoryViewMapper.selectList(null);
		if (CollectionUtils.isEmpty(baseCategoryViews)) {
			return jsonObjects;
		}

		// 根据一级分类进行分组。结果是一个Map<category1Id, 该组数据>
		Map<Long, List<BaseCategoryView>> category1Map = baseCategoryViews.stream().collect(Collectors.groupingBy(BaseCategoryView::getCategory1Id));
		// 遍历15个kv，转变成一级分类，放入jsonObjects
		category1Map.forEach((category1Id, category2s) -> {
			// 初始化每一个一级分类的json对象放入一级分类的集合
			JSONObject jsonObject1 = new JSONObject();
			jsonObjects.add(jsonObject1);
			jsonObject1.put("categoryId", category1Id);
			// 从二级分类中的第一个数据中获取一级分类的名称：有该组数据的情况下，该组数据至少有一条
			jsonObject1.put("categoryName", category2s.get(0).getCategory1Name());
			// 初始化二级分类集合
			List<JSONObject> jsonObjects2 = new ArrayList<>();
			jsonObject1.put("categoryChild", jsonObjects2); // 把二级分类放入一级分类

			// 通过二级分类id对一级分类下的子分类进行分组
			Map<Long, List<BaseCategoryView>> category2Map = category2s.stream().collect(Collectors.groupingBy(BaseCategoryView::getCategory2Id));
			category2Map.forEach((category2Id, category3s) -> {
				JSONObject jsonObject2 = new JSONObject();
				jsonObjects2.add(jsonObject2);
				jsonObject2.put("categoryId", category2Id);
				// 从三级级分类中的第一个数据中获取二级分类的名称：有该组数据的情况下，该组数据至少有一条
				jsonObject2.put("categoryName", category3s.get(0).getCategory2Name());
				// 初始化二级分类集合
				jsonObject2.put("categoryChild", category3s.stream().map(baseCategoryView -> {
					JSONObject jsonObject3 = new JSONObject();
					jsonObject3.put("categoryId", baseCategoryView.getCategory3Id());
					jsonObject3.put("categoryName", baseCategoryView.getCategory3Name());
					return jsonObject3;
				}).collect(Collectors.toList()));
			});
		});

		return jsonObjects;
	}

	@Override
	public List<BaseAttribute> findAttribute(Long category1Id) {

		return this.baseAttributeMapper.findAttribute(category1Id);
	}

	@Override
	public BaseCategoryView getAllLevelCategories(Long category3Id) {
		return this.baseCategoryViewMapper.selectById(category3Id);
	}

	@Override
	public List<BaseCategory3> findTopBaseCategory3(Long category1Id) {
		// 先根据一级分类id查询二级分类
		List<BaseCategory2> baseCategory2s = this.baseCategory2Mapper.selectList(new LambdaQueryWrapper<BaseCategory2>().eq(BaseCategory2::getCategory1Id, category1Id));
		if (CollectionUtils.isEmpty(baseCategory2s)) {
			return null;
		}
		List<Long> category2Ids = baseCategory2s.stream().map(BaseCategory2::getId).collect(Collectors.toList());

		// 根据二级分类id集合查询置顶的三级分类
		return this.baseCategory3Mapper.selectList(new LambdaQueryWrapper<BaseCategory3>().in(BaseCategory3::getCategory2Id, category2Ids).eq(BaseCategory3::getIsTop, 1).last("limit 7"));
	}

	@Override
	public JSONObject getBaseCategoryList(Long category1Id) {
		JSONObject jsonObject = new JSONObject();

		// 一次性查询出所有的一二三级分类
		List<BaseCategoryView> baseCategoryViews = this.baseCategoryViewMapper.selectList(new LambdaQueryWrapper<BaseCategoryView>().eq(BaseCategoryView::getCategory1Id, category1Id));
		if (CollectionUtils.isEmpty(baseCategoryViews)) {
			return jsonObject;
		}

		jsonObject.put("categoryId", category1Id);
		// 从二级分类中的第一个数据中获取一级分类的名称：有该组数据的情况下，该组数据至少有一条
		jsonObject.put("categoryName", baseCategoryViews.get(0).getCategory1Name());
		// 初始化二级分类集合
		List<JSONObject> jsonObjects2 = new ArrayList<>();
		jsonObject.put("categoryChild", jsonObjects2); // 把二级分类放入一级分类

		// 通过二级分类id对一级分类下的子分类进行分组
		Map<Long, List<BaseCategoryView>> category2Map = baseCategoryViews.stream().collect(Collectors.groupingBy(BaseCategoryView::getCategory2Id));
		category2Map.forEach((category2Id, category3s) -> {
			JSONObject jsonObject2 = new JSONObject();
			jsonObjects2.add(jsonObject2);
			jsonObject2.put("categoryId", category2Id);
			// 从三级级分类中的第一个数据中获取二级分类的名称：有该组数据的情况下，该组数据至少有一条
			jsonObject2.put("categoryName", category3s.get(0).getCategory2Name());
			// 初始化二级分类集合
			jsonObject2.put("categoryChild", category3s.stream().map(baseCategoryView -> {
				JSONObject jsonObject3 = new JSONObject();
				jsonObject3.put("categoryId", baseCategoryView.getCategory3Id());
				jsonObject3.put("categoryName", baseCategoryView.getCategory3Name());
				return jsonObject3;
			}).collect(Collectors.toList()));
		});

		return jsonObject;
	}
}
