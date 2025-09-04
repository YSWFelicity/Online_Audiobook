package com.atguigu.tingshu.album.api;

import com.atguigu.tingshu.album.service.AlbumInfoService;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.login.GuiGuLogin;
import com.atguigu.tingshu.common.result.Result;
import com.atguigu.tingshu.model.album.AlbumAttributeValue;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.AlbumStat;
import com.atguigu.tingshu.query.album.AlbumInfoQuery;
import com.atguigu.tingshu.vo.album.AlbumAttributeValueVo;
import com.atguigu.tingshu.vo.album.AlbumInfoVo;
import com.atguigu.tingshu.vo.album.AlbumListVo;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.io.FileNotFoundException;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Tag(name = "专辑管理")
@RestController
@RequestMapping("api/album/albumInfo")
@SuppressWarnings({"unchecked", "rawtypes"})
public class AlbumInfoApiController {

	@Autowired
	private AlbumInfoService albumInfoService;

	@GuiGuLogin
	@PostMapping("saveAlbumInfo")
	public Result saveAlbumInfo(@RequestBody AlbumInfoVo albumInfoVo) throws FileNotFoundException {
		this.albumInfoService.saveAlbumInfo(albumInfoVo);
		return Result.ok();
	}

	@PostMapping("findAlbumPage/{page}/{limit}")
	public Result<List<AlbumInfo>> findAlbumPage(
			@PathVariable("page") Integer page,
			@PathVariable("limit") Integer limit
	) {
		Page<AlbumInfo> albumInfoPage = this.albumInfoService.page(new Page<>(page, limit), new LambdaQueryWrapper<AlbumInfo>()
				.eq(AlbumInfo::getIsOpen, "1")
				.eq(AlbumInfo::getStatus, SystemConstant.ALBUM_STATUS_PASS));
		return Result.ok(albumInfoPage.getRecords());
	}

	@GuiGuLogin
	@PostMapping("findUserAlbumPage/{page}/{limit}")
	public Result<Page<AlbumListVo>> findUserAlbumPage(
			@PathVariable("page") Integer page,
			@PathVariable("limit") Integer limit,
			@RequestBody AlbumInfoQuery query
	) {
		Page<AlbumListVo> albumListVoPage = this.albumInfoService.findUserAlbumPage(page, limit, query);
		return Result.ok(albumListVoPage);
	}

	@GetMapping("getAlbumInfo/{albumId}")
	public Result<AlbumInfo> getAlbumInfo(@PathVariable("albumId") Long albumId) {
//		try {
//			Thread.sleep(20);
//		} catch (InterruptedException e) {
//			throw new RuntimeException(e);
//		}
		AlbumInfo albumInfo = this.albumInfoService.getAlbumInfo(albumId);
		return Result.ok(albumInfo);
	}

	@GuiGuLogin
	@PutMapping("updateAlbumInfo/{albumId}")
	public Result updateAlbumInfo(@PathVariable("albumId") Long albumId, @RequestBody AlbumInfoVo albumInfoVo) throws FileNotFoundException {
		this.albumInfoService.updateAlbumInfo(albumId, albumInfoVo);
		return Result.ok();
	}

	@GuiGuLogin
	@DeleteMapping("removeAlbumInfo/{albumId}")
	public Result removeAlbumInfo(@PathVariable("albumId") Long albumId) {
		this.albumInfoService.removeAlbumInfo(albumId);
		return Result.ok();
	}

	@GuiGuLogin
	@GetMapping("findUserAllAlbumList")
	public Result<List<AlbumInfo>> findUserAllAlbumList() {
		List<AlbumInfo> albumInfos = this.albumInfoService.findUserAllAlbumList();
		return Result.ok(albumInfos);
	}

	@GetMapping("getAlbumStates/{albumId}")
	public Result<AlbumStatVo> getAlbumStates(@PathVariable Long albumId) {
//		try {
//			Thread.sleep(20);
//		} catch (InterruptedException e) {
//			throw new RuntimeException(e);
//		}
		AlbumStatVo albumStatVo = this.albumInfoService.getAlbumStates(albumId);
		return Result.ok(albumStatVo);
	}

	@GetMapping("getAlbumAttributeValue/{albumId}")
	public Result<List<AlbumAttributeValue>> getAlbumAttributeValue(@PathVariable Long albumId) {
		List<AlbumAttributeValue> albumAttributeValues = this.albumInfoService.getAlbumAttributeValue(albumId);
		return Result.ok(albumAttributeValues);
	}

	@GetMapping("test/lock")
	public Result testLock() {
		this.albumInfoService.testLock();
		return Result.ok("测试分布式锁案例");
	}

	@GetMapping("test/read")
	public Result testRead() {
		this.albumInfoService.testRead();
		return Result.ok("测试读锁！");
	}

	@GetMapping("test/write")
	public Result testWrite() {
		this.albumInfoService.testWrite();
		return Result.ok("测试写锁！");
	}

	@GetMapping("test/latch")
	public Result testLatch() {
		this.albumInfoService.testLatch();
		return Result.ok("班长锁门！");
	}

	@GetMapping("test/count/down")
	public Result testCountDown() {
		this.albumInfoService.testCountDown();
		return Result.ok("出来了一位同学！");
	}

	@GetMapping("getChangedStats/{startTime}/{endTime}")
	public Result<List<Long>> getChangedStats(@PathVariable("startTime")String startTime, @PathVariable("endTime")String endTime){
		List<Long> albumIds = this.albumInfoService.getChangedStats(startTime, endTime);
		return Result.ok(albumIds);
	}

	@PostMapping("getAlbumStateByAlbumIds")
	public Result<List<AlbumStatVo>> getAlbumStateByAlbumIds(@RequestBody List<Long> albumIds){
		List<AlbumStatVo> albumStatVos = this.albumInfoService.getAlbumStateByAlbumIds(albumIds);
		return Result.ok(albumStatVos);
	}
}


