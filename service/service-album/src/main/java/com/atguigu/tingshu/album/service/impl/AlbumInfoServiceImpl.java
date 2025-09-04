package com.atguigu.tingshu.album.service.impl;

import com.atguigu.tingshu.album.mapper.AlbumAttributeValueMapper;
import com.atguigu.tingshu.album.mapper.AlbumInfoMapper;
import com.atguigu.tingshu.album.mapper.AlbumStatMapper;
import com.atguigu.tingshu.album.service.AlbumInfoService;
import com.atguigu.tingshu.album.service.AlbumStatService;
import com.atguigu.tingshu.album.util.DistributedClient;
import com.atguigu.tingshu.album.util.DistributedLock;
import com.atguigu.tingshu.album.util.RedisDistributedLock;
import com.atguigu.tingshu.common.cache.GuiGuCache;
import com.atguigu.tingshu.common.constant.KafkaConstant;
import com.atguigu.tingshu.common.constant.RedisConstant;
import com.atguigu.tingshu.common.constant.SystemConstant;
import com.atguigu.tingshu.common.service.KafkaService;
import com.atguigu.tingshu.common.util.AuthContextHolder;
import com.atguigu.tingshu.model.album.AlbumAttributeValue;
import com.atguigu.tingshu.model.album.AlbumInfo;
import com.atguigu.tingshu.model.album.AlbumStat;
import com.atguigu.tingshu.query.album.AlbumInfoQuery;
import com.atguigu.tingshu.vo.album.AlbumAttributeValueVo;
import com.atguigu.tingshu.vo.album.AlbumInfoVo;
import com.atguigu.tingshu.vo.album.AlbumListVo;
import com.atguigu.tingshu.vo.album.AlbumStatVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.google.common.hash.BloomFilter;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.redisson.api.RCountDownLatch;
import org.redisson.api.RLock;
import org.redisson.api.RReadWriteLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import com.google.common.base.Charsets;
import com.google.common.hash.BloomFilter;
import com.google.common.hash.Funnels;

import java.io.FileNotFoundException;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
@SuppressWarnings({"unchecked", "rawtypes"})
public class AlbumInfoServiceImpl extends ServiceImpl<AlbumInfoMapper, AlbumInfo> implements AlbumInfoService {

	@Autowired
	private AlbumInfoMapper albumInfoMapper;

	@Autowired
	private AlbumAttributeValueMapper attributeValueMapper;

	@Autowired
	private AlbumStatMapper albumStatMapper;

	@Autowired
	private AlbumStatService albumStatService;

	@Autowired
	private KafkaService kafkaService;

	@Autowired
	private RedisTemplate redisTemplate;

	@Resource
	private DistributedClient distributedClient;

	@Resource
	private RedissonClient redissonClient;

	@Transactional(rollbackFor = Exception.class)
	@Override
	public void saveAlbumInfo(AlbumInfoVo albumInfoVo) {
		// 1.保存专辑信息表
		AlbumInfo albumInfo = new AlbumInfo();
		BeanUtils.copyProperties(albumInfoVo, albumInfo);
		// 设置当前用户的id
		Long userId = AuthContextHolder.getUserId();
		albumInfo.setUserId(userId == null ? 1 : userId);
		albumInfo.setTracksForFree(5);
		albumInfo.setSecondsForFree(30);
		albumInfo.setStatus(SystemConstant.ALBUM_STATUS_PASS);
		this.save(albumInfo);
		// 主键回写获取专辑id
		Long albumInfoId = albumInfo.getId();

		// 2.保存专辑标签值表
		List<AlbumAttributeValueVo> albumAttributeValueVoList = albumInfoVo.getAlbumAttributeValueVoList();
		if (!CollectionUtils.isEmpty(albumAttributeValueVoList)) {
			albumAttributeValueVoList.forEach(albumAttributeValueVo -> {
				AlbumAttributeValue albumAttributeValue = new AlbumAttributeValue();
				BeanUtils.copyProperties(albumAttributeValueVo, albumAttributeValue);
				albumAttributeValue.setAlbumId(albumInfoId);
				this.attributeValueMapper.insert(albumAttributeValue);
			});
		}

//		new FileInputStream("xxx");

//		try {
//			TimeUnit.SECONDS.sleep(3);
//		} catch (InterruptedException e) {
//			throw new RuntimeException(e);
//		}

		// 3.保存统计信息：专辑状态表
		// this.saveAlbumStat(albumInfoId);
		this.albumStatService.saveAlbumStat(albumInfoId);

		if (StringUtils.equals(albumInfo.getIsOpen(), "1")) {
			this.kafkaService.sendMsg(KafkaConstant.QUEUE_ALBUM_UPPER, albumInfoId.toString());
		}

//		int i = 1/0;
	}

	@Override
	public Page<AlbumListVo> findUserAlbumPage(Integer page, Integer limit, AlbumInfoQuery query) {
		// 设置用户id
		Long userId = AuthContextHolder.getUserId();
		query.setUserId(userId == null ? 1 : userId);
		return this.albumInfoMapper.findUserAlbumPage(new Page<>(page, limit), query);
	}

	@GuiGuCache(prefix = RedisConstant.ALBUM_INFO_PREFIX,
			timeout = RedisConstant.CACHE_TIMEOUT, random = RedisConstant.ALBUM_TIMEOUT,
			lock = RedisConstant.ALBUM_LOCK_PREFIX, bfName = RedisConstant.ALBUM_BLOOM_FILTER
	)
	@Override
	public AlbumInfo getAlbumInfo(Long albumId) {
		// 查询专辑
		AlbumInfo albumInfo = this.getById(albumId);
		if (albumInfo != null) {
			// 根据专辑查询专辑标签值
			List<AlbumAttributeValue> albumAttributeValues = this.attributeValueMapper.selectList(new LambdaQueryWrapper<AlbumAttributeValue>().eq(AlbumAttributeValue::getAlbumId, albumId));
			albumInfo.setAlbumAttributeValueVoList(albumAttributeValues);
		}
		return albumInfo;
	}

	//    @Override
	public AlbumInfo getAlbumInfo2(Long albumId) {

		// 1.先查询缓存，如果命中则直接返回
		AlbumInfo albumInfo = (AlbumInfo) this.redisTemplate.opsForValue().get(RedisConstant.ALBUM_INFO_PREFIX + albumId);
		if (albumInfo != null) {
			return albumInfo;
		}

		// 为了防止缓存击穿，添加分布式锁
		RLock fairLock = this.redissonClient.getFairLock("album:lock:" + albumId);
		fairLock.lock();

		try {
			// 再次查询缓存，如果命中则直接返回。在获取锁的过程中，可能有其他请求已经获取了锁并把数据放入了缓存
			albumInfo = (AlbumInfo) this.redisTemplate.opsForValue().get(RedisConstant.ALBUM_INFO_PREFIX + albumId);
			if (albumInfo != null) {
				return albumInfo;
			}

			// 查询专辑
			albumInfo = this.getById(albumId);
			if (albumInfo != null) {
				// 根据专辑查询专辑标签值
				List<AlbumAttributeValue> albumAttributeValues = this.attributeValueMapper.selectList(new LambdaQueryWrapper<AlbumAttributeValue>().eq(AlbumAttributeValue::getAlbumId, albumId));
				albumInfo.setAlbumAttributeValueVoList(albumAttributeValues);
			}
			// 2.放入缓存
			if (albumInfo == null) {
				// 为了防止缓存穿透：数据即使为空也缓存，只是缓存时间不宜太长。
				this.redisTemplate.opsForValue().set(RedisConstant.ALBUM_INFO_PREFIX + albumId, albumInfo, RedisConstant.ALBUM_TEMPORARY_TIMEOUT, TimeUnit.SECONDS);
			} else {
				// 为了防止缓存雪崩，给缓存时间添加随机值
				this.redisTemplate.opsForValue().set(RedisConstant.ALBUM_INFO_PREFIX + albumId, albumInfo, RedisConstant.CACHE_TIMEOUT + new Random().nextInt(600), TimeUnit.SECONDS);
			}

			return albumInfo;
		} finally {
			fairLock.unlock();
		}
	}

	@Transactional
	@Override
	public void updateAlbumInfo(Long albumId, AlbumInfoVo albumInfoVo) {
		AlbumInfo albumInfo = new AlbumInfo();
		BeanUtils.copyProperties(albumInfoVo, albumInfo);
		albumInfo.setId(albumId);
		this.updateById(albumInfo);

		// 更新专辑标签值表：先删除该专辑所有的标签及值 再去新增
		this.attributeValueMapper.delete(new LambdaUpdateWrapper<AlbumAttributeValue>().eq(AlbumAttributeValue::getAlbumId, albumId));
		List<AlbumAttributeValueVo> albumAttributeValueVoList = albumInfoVo.getAlbumAttributeValueVoList();
		if (!CollectionUtils.isEmpty(albumAttributeValueVoList)) {
			albumAttributeValueVoList.forEach(albumAttributeValueVo -> {
				AlbumAttributeValue albumAttributeValue = new AlbumAttributeValue();
				BeanUtils.copyProperties(albumAttributeValueVo, albumAttributeValue);
				albumAttributeValue.setAlbumId(albumId);
				this.attributeValueMapper.insert(albumAttributeValue);
			});
		}

		if (StringUtils.equals(albumInfoVo.getIsOpen(), "1")) {
			this.kafkaService.sendMsg(KafkaConstant.QUEUE_ALBUM_UPPER, albumId.toString());
		} else {
			this.kafkaService.sendMsg(KafkaConstant.QUEUE_ALBUM_LOWER, albumId.toString());
		}
	}

	@Transactional
	@Override
	public void removeAlbumInfo(Long albumId) {
		this.removeById(albumId);

		this.albumStatMapper.delete(new LambdaUpdateWrapper<AlbumStat>().eq(AlbumStat::getAlbumId, albumId));

		this.attributeValueMapper.delete(new LambdaUpdateWrapper<AlbumAttributeValue>().eq(AlbumAttributeValue::getAlbumId, albumId));

		this.kafkaService.sendMsg(KafkaConstant.QUEUE_ALBUM_LOWER, albumId.toString());
	}

	@Override
	public List<AlbumInfo> findUserAllAlbumList() {
		Long userId = AuthContextHolder.getUserId();
		return this.list(new LambdaQueryWrapper<AlbumInfo>()
				.eq(AlbumInfo::getUserId, userId == null ? 1 : userId)
				.orderByDesc(AlbumInfo::getId)
				.select(AlbumInfo::getAlbumTitle, AlbumInfo::getId));
	}

	@Override
	public AlbumStatVo getAlbumStates(Long albumId) {
		return this.albumStatMapper.getAlbumStates(albumId);
	}

	@Override
	public List<AlbumAttributeValue> getAlbumAttributeValue(Long albumId) {
		return this.attributeValueMapper.selectList(new LambdaQueryWrapper<AlbumAttributeValue>().eq(AlbumAttributeValue::getAlbumId, albumId));
	}

	@Override
	public void testLock() {
		RLock lock = this.redissonClient.getLock("lock");
		lock.lock();
		try {
			Object numObj = this.redisTemplate.opsForValue().get("num");
			if (numObj == null) {
				this.redisTemplate.opsForValue().set("num", 1);
				return;
			}
			Integer num = Integer.parseInt(numObj.toString());
			this.redisTemplate.opsForValue().set("num", ++num);

			this.testSubLock();
		} finally {
			lock.unlock();
		}
	}

	@Override
	public void testRead() {
		RReadWriteLock rwLock = this.redissonClient.getReadWriteLock("rwLock");
		rwLock.readLock().lock(10, TimeUnit.SECONDS);
		System.out.println("。。。。。。。");
//        rwLock.readLock().unlock();
	}

	@Override
	public void testWrite() {
		RReadWriteLock rwLock = this.redissonClient.getReadWriteLock("rwLock");
		rwLock.writeLock().lock(10, TimeUnit.SECONDS);
		System.out.println("============");
//        rwLock.writeLock().unlock();
	}

	@Override
	public void testLatch() {
		try {
			RCountDownLatch cdl = this.redissonClient.getCountDownLatch("cdl");
			cdl.trySetCount(6);
			cdl.await();
			System.out.println("执行锁门。。。。");
		} catch (InterruptedException e) {
			throw new RuntimeException(e);
		}
	}

	@Override
	public void testCountDown() {
		RCountDownLatch cdl = this.redissonClient.getCountDownLatch("cdl");
		// 执行同学出门的业务操作
		System.out.println("==============");
		cdl.countDown();
	}

	@Override
	public List<Long> getChangedStats(String startTime, String endTime) {
		List<AlbumStat> albumStats = this.albumStatMapper.selectList(new LambdaQueryWrapper<AlbumStat>().between(AlbumStat::getUpdateTime, startTime, endTime));
		if (CollectionUtils.isEmpty(albumStats)){
			return null;
		}
		return albumStats.stream().map(AlbumStat::getAlbumId).distinct().collect(Collectors.toList());
	}

	@Override
	public List<AlbumStatVo> getAlbumStateByAlbumIds(List<Long> albumIds) {

		return this.albumStatMapper.getAlbumStateByAlbumIds(albumIds);
	}

	public void testSubLock() {
		RLock lock = this.redissonClient.getLock("lock");
		lock.lock();
		System.out.println("===============");
		lock.unlock();
	}

	//    @Override
	// public void testLock4() {
	// 	DistributedLock lock = this.distributedClient.getRedisLock("lock");
	// 	lock.lock();
	// 	try {
	// 		Object numObj = this.redisTemplate.opsForValue().get("num");
	// 		if (numObj == null) {
	// 			this.redisTemplate.opsForValue().set("num", 1);
	// 			return;
	// 		}
	// 		Integer num = Integer.parseInt(numObj.toString());
	// 		this.redisTemplate.opsForValue().set("num", ++num);
	//
	// 		this.testSubLock();
	//
	// 	} finally {
	// 		lock.unlock();
	// 	}
	// }

	// public void testSubLock4() {
	// 	DistributedLock lock = this.distributedClient.getRedisLock("lock");
	// 	lock.lock();
	// 	System.out.println("==========================");
	// 	lock.unlock();
	// }

	//    @Override
	public void testLock3() {

		// 加锁
		String uuid = UUID.randomUUID().toString();
		RedisDistributedLock lock = new RedisDistributedLock(redisTemplate, "lock", uuid);
		lock.lock();

		try {
			Object numObj = this.redisTemplate.opsForValue().get("num");
			if (numObj == null) {
				this.redisTemplate.opsForValue().set("num", 1);
				return;
			}
			Integer num = Integer.parseInt(numObj.toString());
			this.redisTemplate.opsForValue().set("num", ++num);

//            this.testSubLock(uuid);
			try {
				TimeUnit.SECONDS.sleep(1000);
			} catch (InterruptedException e) {
				throw new RuntimeException(e);
			}

		} finally {
			// 解锁
			lock.unlock();
		}
	}

	public void testSubLock3(String uuid) {
		RedisDistributedLock lock = new RedisDistributedLock(redisTemplate, "lock", uuid);
		lock.lock();
		System.out.println("==========================");
		lock.unlock();
	}

	//	@Override
	public void testLock2() {
		// 加锁：set k v nx ex 3
		String uuid = UUID.randomUUID().toString();
		Boolean lock = this.redisTemplate.opsForValue().setIfAbsent("lock", uuid, 3, TimeUnit.SECONDS);
		if (!lock) {
			try {
				// 获取锁失败，进行自旋
				Thread.sleep(50);
				this.testLock();
			} catch (InterruptedException e) {
				throw new RuntimeException(e);
			}
		} else {
			// 获取锁成功，执行业务
			// this.redisTemplate.expire("lock", 3, TimeUnit.SECONDS);

			Object numObj = this.redisTemplate.opsForValue().get("num");
			if (numObj == null) {
				this.redisTemplate.opsForValue().set("num", 1);
				return;
			}
			Integer num = Integer.parseInt(numObj.toString());
			this.redisTemplate.opsForValue().set("num", ++num);

			// 解锁
			String script = "if redis.call('get', KEYS[1]) == ARGV[1] " +
					"then " +
					"	return redis.call('del', KEYS[1]) " +
					"else " +
					"	return 0 " +
					"end";
			this.redisTemplate.execute(new DefaultRedisScript(script, Boolean.class), Arrays.asList("lock"), uuid);
			// 先判断是否自己的锁如果是则删除
//			if (StringUtils.equals(uuid, this.redisTemplate.opsForValue().get("lock").toString())) {
//				this.redisTemplate.delete("lock");
//			}
		}

	}

	public static void main(String[] args) {
		BloomFilter<String> bloomFilter = BloomFilter.create(Funnels.stringFunnel(Charsets.UTF_8), 20, 0.3);
		bloomFilter.put("1");
		bloomFilter.put("2");
		bloomFilter.put("3");
		bloomFilter.put("4");
		bloomFilter.put("5");
		bloomFilter.put("6");
		bloomFilter.put("7");
		System.out.println(bloomFilter.mightContain("1"));
		System.out.println(bloomFilter.mightContain("3"));
		System.out.println(bloomFilter.mightContain("5"));
		System.out.println(bloomFilter.mightContain("7"));
		System.out.println(bloomFilter.mightContain("8"));
		System.out.println(bloomFilter.mightContain("9"));
		System.out.println(bloomFilter.mightContain("10"));
		System.out.println(bloomFilter.mightContain("11"));
		System.out.println(bloomFilter.mightContain("12"));
		System.out.println(bloomFilter.mightContain("13"));
		System.out.println(bloomFilter.mightContain("14"));
		System.out.println(bloomFilter.mightContain("15"));
		System.out.println(bloomFilter.mightContain("16"));
		System.out.println(bloomFilter.mightContain("17"));
		System.out.println(bloomFilter.mightContain("18"));
		System.out.println(bloomFilter.mightContain("19"));
	}

}
