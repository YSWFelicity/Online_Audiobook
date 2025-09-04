package com.atguigu.tingshu.search.service.impl;

import com.atguigu.tingshu.album.client.AlbumInfoFeignClient;
import com.atguigu.tingshu.album.client.CategoryFeignClient;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.BaseCategoryView;
import com.atguigu.tingshu.search.service.ItemService;
import com.atguigu.tingshu.user.client.UserInfoFeignClient;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import com.atguigu.tingshu.vo.search.ItemVo;
import com.atguigu.tingshu.vo.user.UserInfoVo;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.concurrent.*;

@Slf4j
@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class ItemServiceImpl implements ItemService {

    @Resource
    private AlbumInfoFeignClient albumInfoFeignClient;

    @Resource
    private CategoryFeignClient categoryFeignClient;

    @Resource
    private UserInfoFeignClient userInfoFeignClient;


    @Resource
    private ExecutorService executorService;

    @Override
    public ItemVo loadData(Long albumId) {

        ItemVo itemVo = new ItemVo();

        // 根据专辑id查询专辑信息
        CompletableFuture<AlbumInfo> albumInfoFuture = CompletableFuture.supplyAsync(() -> {
            Result<AlbumInfo> albumInfoResult = this.albumInfoFeignClient.getAlbumInfo(albumId);
            Assert.notNull(albumInfoResult, "专辑详情页，获取专辑信息失败！");
            AlbumInfo albumInfo = albumInfoResult.getData();
            Assert.notNull(albumInfo, "专辑详情页，对应的专辑不存在！");
            itemVo.setAlbumInfo(albumInfo);
            return albumInfo;
        }, executorService);

        // 获取主播信息
        CompletableFuture<Void> announcerFuture = albumInfoFuture.thenAcceptAsync(albumInfo -> {
            Result<UserInfoVo> userResult = this.userInfoFeignClient.getUserById(albumInfo.getUserId());
            Assert.notNull(userResult, "专辑详情页，获取主播信息失败！");
            UserInfoVo userInfoVo = userResult.getData();
            Assert.notNull(userResult, "专辑详情页，该专辑没有对应的主播！");
            itemVo.setAnnouncer(userInfoVo);
        }, executorService);

        // 根据专辑中的三级分类id查询三级分类
        CompletableFuture<Void> categoryFuture = albumInfoFuture.thenAcceptAsync(albumInfo -> {
            Result<BaseCategoryView> categoryViewResult = this.categoryFeignClient.getAllLevelCategories(albumInfo.getCategory3Id());
            Assert.notNull(categoryViewResult, "专辑详情页，获取三级分类信息失败！");
            BaseCategoryView baseCategoryView = categoryViewResult.getData();
            itemVo.setBaseCategoryView(baseCategoryView);
        }, executorService);

        // 根据专辑id查询统计信息
        CompletableFuture<Void> stateFuture = CompletableFuture.runAsync(() -> {
            Result<AlbumStatVo> albumStatResult = this.albumInfoFeignClient.getAlbumStates(albumId);
            Assert.notNull(albumStatResult, "专辑详情页，获取专辑统计信息失败！");
            AlbumStatVo albumStatVo = albumStatResult.getData();
            itemVo.setAlbumStatVo(albumStatVo);
        }, executorService);

        CompletableFuture.allOf(announcerFuture, categoryFuture, stateFuture).join();

        return itemVo;
    }

    public static void main(String[] args) throws IOException {

        CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> {
            System.out.println("这是CompletableFuture的supplyAsync初始化多线程！" + Thread.currentThread().getName());
//            int i = 1/0;
            return "hello CompletableFuture";
        });
        CompletableFuture<String> future1 = future.thenApplyAsync(t -> {
            System.out.println("=============================thenApplyAsync");
            try {
                TimeUnit.SECONDS.sleep(3);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            System.out.println("上一个任务的结果集：" + t);
            return "hello thenApplyAsync";
        });
        CompletableFuture<Void> future2 = future.thenAcceptAsync(t -> {
            System.out.println("=============================thenAcceptAsync");
            try {
                TimeUnit.SECONDS.sleep(4);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            System.out.println("上一个任务的结果集：" + t);
        });
        CompletableFuture<Void> future3 = future.thenRunAsync(() -> {
            System.out.println("=============================thenRunAsync");
            try {
                TimeUnit.SECONDS.sleep(5);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            System.out.println("无法获取上一个任务的结果集，也没有自己的结果集");
        });

        CompletableFuture.anyOf(future1, future2, future3).join();

//                .whenCompleteAsync((t, u) -> {
//            System.out.println("================================whenCompleteAsync");
//            System.out.println("返回结果集t: " + t);
//            System.out.println("异常信息u: " + u);
//        }).exceptionallyAsync(ex -> {
//            System.out.println("================================exceptionallyAsync");
//            System.out.println("异常信息: " + ex);
//            return "hello exceptionallyAsync";
//        });

        System.out.println("这是main方法！" + Thread.currentThread().getName());
        System.in.read();
//        executorService.shutdown(); // 一般不手动关闭
    }
}

class MyThread extends Thread{
    @Override
    public void run() {
        System.out.println("这是通过继承Thread基类实现多线程程序！" + Thread.currentThread().getName());
//        new FileInputStream("xxx");
    }
}
