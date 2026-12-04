package com.yiju.service.impl;

import cn.hutool.core.util.BooleanUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yiju.dto.Result;
import com.yiju.entity.Shop;
import com.yiju.mapper.ShopMapper;
import com.yiju.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yiju.utils.CacheClient;
import com.yiju.utils.RedisData;
import com.yiju.utils.SystemConstants;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.yiju.utils.RedisConstants.*;

/**
 * 商铺服务实现
 */
@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {

    @Resource
    private CacheClient cacheClient;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public Result queryById(Long id) {
        //缓存穿透的处理
//        Shop shop = cacheClient.queryWithPassThrough(
//                CACHE_SHOP_KEY, id, Shop.class, this::getById, CACHE_SHOP_TTL, TimeUnit.MINUTES);

        //互斥锁解决缓存击穿问题
        // Shop shop = queryWithMutex(id);

        //使用逻辑过期来解决缓存击穿问题
        Shop shop = cacheClient.queryWithLogicalExpire(
                CACHE_SHOP_KEY, id, Shop.class, this::getById, 10L, TimeUnit.SECONDS
        );

        //判断商铺是否存在
        if (shop == null){
            return Result.fail("商铺不存在");
        }
        //返回商铺信息
        return Result.ok(shop);
    }


    //创建缓存线程池
    private final ExecutorService CACHE_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);

    //使用逻辑过期来解决缓存击穿问题
    /* public Shop queryWithLogicalExpire(Long id) {
        String key = CACHE_SHOP_KEY + id;
        //1.从redis中查询商铺的缓存
        String shopJson = stringRedisTemplate.opsForValue().get(key);
        //2.判断缓存是否存在
        if (StringUtils.isBlank(shopJson)) {
            //3.如果缓存不存在，返回null
            return null;
        }

        //4.命中缓存，需要先把json字符串转换为Shop对象
        RedisData redisData = JSONUtil.toBean(shopJson, RedisData.class);
        Shop shop = JSONUtil.toBean((JSONObject) redisData.getData(), Shop.class);
        LocalDateTime expireTime = redisData.getExpireTime();

        //5.判断缓存是否逻辑过期
        if (expireTime.isAfter(LocalDateTime.now())) {
            //5.1未过期，直接返回店铺的信息
            return shop;
        }

        //5.2已经过期，需要重建缓存
        //6.缓存重建
        //6.1获得互斥锁
        String lockKey = LOCK_SHOP_KEY + id;
        //6.2判断是否获取锁成功
        boolean isLock = tryLock(lockKey);
        //6.3如果获取锁成功，开启独立的线程，重建缓存
        if (isLock) {
            //6.3.1开启独立的线程
            CACHE_REBUILD_EXECUTOR.submit(() -> {
                try {
                    //重建缓存
                    this.saveShop2Redis(id,20L);
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    //6.3.2释放锁
                    unlock(lockKey);
                }
            });
        }
        //6.4返回过期的商铺信息
        return shop;
    }*/




    /**
     * 互斥锁解决缓存击穿问题
     */
    /*public Shop queryWithMutex(Long id) {
        String key = CACHE_SHOP_KEY + id;
        //1.从redis中查询商铺的缓存
        String shopJson = stringRedisTemplate.opsForValue().get(key);
        //2.判断缓存是否存在
        if (StringUtils.isNotBlank(shopJson)) {
            //3.如果存在，返回缓存中的数据
            //3.1 将缓存中的json字符串转换为Shop对象
            Shop shop = JSONUtil.toBean(shopJson, Shop.class);
            return shop;
        }

        //判断缓存是否为空值，如果不是null，即是“”，则返回错误信息
        if (shopJson != null) {
            return null;
        }

        //4如果缓存不存在，实现缓存重建
        //4.1获取互斥锁
        String lockKey = "lock:shop:" + id;
        Shop shop = null;
        try {
            boolean isLock = tryLock(lockKey);
            //4.2判断是否获取成功
            if (!isLock) {
                //4.3如果获取失败，休眠并且重试
                Thread.sleep(50);
                return queryWithMutex(id);
            }

            //4.4如果获取互斥锁成功，重建缓存，根据id从数据库中查询商铺的详情
            shop = getById(id);
            //4.5休眠200毫秒，模拟数据库查询时间
            Thread.sleep(200);

            //5.如果数据库的商铺不存在，返回错误信息
            if (shop == null) {
                //缓存空值，避免缓存穿透；
                stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }

            //6.如果数据库的商铺存在，将商铺的详情保存到redis中
            stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(shop),CACHE_SHOP_TTL, TimeUnit.MINUTES);

        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            //7.释放互斥锁
            unlock(lockKey);
        }
        //8.返回成功，将商铺的详情返回给客户端
        return shop;
    }*/


    /**
     * 缓存穿透的处理
     */
   /* public Shop queryWithPassThrough(Long id) {
        String key = CACHE_SHOP_KEY + id;
        //1.从redis中查询商铺的缓存
        String shopJson = stringRedisTemplate.opsForValue().get(key);
        //2.判断缓存是否存在
        if (StringUtils.isNotBlank(shopJson)) {
            //3.如果存在，返回缓存中的数据
            //3.1 将缓存中的json字符串转换为Shop对象
            Shop shop = JSONUtil.toBean(shopJson, Shop.class);
            return shop;
        }

        //判断缓存是否为空值，如果不是null，即是“”，则返回错误信息
        if (shopJson != null) {
            return null;
        }

        //4.如果缓存不存在，根据id从数据库中查询商铺的详情
        Shop shop = getById(id);
        //5.如果数据库的商铺不存在，返回错误信息
        if (shop == null) {
            //缓存空值，避免缓存穿透；
            stringRedisTemplate.opsForValue().set(key, "", CACHE_NULL_TTL, TimeUnit.MINUTES);

            return null;
        }

        //6.如果数据库的商铺存在，将商铺的详情保存到redis中
        stringRedisTemplate.opsForValue().set(key,JSONUtil.toJsonStr(shop),CACHE_SHOP_TTL, TimeUnit.MINUTES);
        //7.返回成功，将商铺的详情返回给客户端
        return shop;
    }*/


    //给缓存添加逻辑过期时间
    /*public void saveShop2Redis(Long id, Long expireSeconds) throws InterruptedException {
        //1.查询店铺数据
        Shop shop = getById(id);
        //模拟重建缓存的时间，200毫秒
        //Thread.sleep(200);
        //2.封装逻辑过期时间
        RedisData redisData = new RedisData();
        redisData.setData(shop);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(expireSeconds));
        //3.写入redis中
        stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(redisData));
    }*/


    //缓存更新策略：先更新数据库，再删除缓存，查询时重建缓存
    @Transactional
    @Override
    public Result update(Shop shop) {
        //1.判断商铺是否存在
        Long id = shop.getId();
        if (id == null) {
            return Result.fail("商铺的id不能为空");
        }
        //2.更新数据库中的数据
        updateById(shop);
        //3.根据id删除redis中的缓存
        stringRedisTemplate.delete(CACHE_SHOP_KEY + id);

        return Result.ok();
    }

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        //1.判断是否需要根据坐标查询
        if (x == null || y == null) {
            //不需要坐标查询，按照数据库查询
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
            //返回数据
            return Result.ok(page.getRecords());
        }
        //2.计算分页的参数
        int from = (current - 1) * SystemConstants.DEFAULT_PAGE_SIZE;
        int end = current * SystemConstants.DEFAULT_PAGE_SIZE;

        //3.查询redis，按照距离排序，分页。结果：shopId，distance
        String key = SHOP_GEO_KEY + typeId;
        GeoResults<RedisGeoCommands.GeoLocation<String>> results = stringRedisTemplate.opsForGeo()
                .search(
                        key,
                        GeoReference.fromCoordinate(x, y),
                        new Distance(5000),
                        RedisGeoCommands.GeoRadiusCommandArgs.newGeoSearchArgs().includeDistance().limit(end)
                );
        //4.判断查询结果是否为空
        if (results == null) {
            return  Result.ok(Collections.emptyList());
        }
        //5.解析出商铺
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();
        //没有下一页了
        if (list.size() <= from) {
            return Result.ok(Collections.emptyList());
        }

        //5.1截取from-end的商铺
        List<Long> ids = new ArrayList<>(list.size());
        HashMap<String, Distance> distanceMap = new HashMap<>(list.size());
        list.stream().skip(from).forEach(result -> {
            //5.2获取店铺id
            String shopIdStr = result.getContent().getName();
            ids.add(Long.parseLong(shopIdStr));
            //5.3获取距离
            Distance distance = result.getDistance();
            distanceMap.put(shopIdStr, distance);
        });

        //6.根据id查询shop的详情
        String idStr = StrUtil.join(",", ids);
        List<Shop> shops = query().in("id", ids).last("ORDER BY FIELD(id," + idStr + ")").list();
        for (Shop shop : shops) {
            shop.setDistance(distanceMap.get(shop.getId().toString()).getValue());
        }
        return Result.ok(shops);
    }

    //获取锁，避免缓存击穿的问题
   /* private boolean tryLock(String key) {
        Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1", 10, TimeUnit.SECONDS);
        return BooleanUtil.isTrue(flag);
    }*/

    //释放锁
    /*private void unlock(String key) {
        stringRedisTemplate.delete(key);
    }*/
}