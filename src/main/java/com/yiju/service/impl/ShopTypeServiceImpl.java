package com.yiju.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.yiju.dto.Result;
import com.yiju.entity.ShopType;
import com.yiju.mapper.ShopTypeMapper;
import com.yiju.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

import java.util.List;

import static com.yiju.utils.RedisConstants.CACHE_SHOP_TYPE_KEY;

/**
 * 店铺类型服务实现
 */
@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Override
    public Result queryShopType() {
        String key = CACHE_SHOP_TYPE_KEY;
        //1.从缓存中查询店铺类型
        String shopTypeJsonStr = stringRedisTemplate.opsForValue().get(key);
        //2.如果缓存中存在,直接返回缓存中的数据
        if (StringUtils.isNotBlank(shopTypeJsonStr)) {
            List<ShopType> shopTypeList = JSONUtil.toList(shopTypeJsonStr, ShopType.class);
//            System.out.println(shopTypeList);
            return Result.ok(shopTypeList);
        }
        //3.如果缓存中不存在,从数据库中查询商品类型
        List<ShopType> shopTypeList = baseMapper.selectList(null);
//        System.out.println(shopTypeList);

        //4.如果数据库中不存在,返回错误信息
        if (shopTypeList.isEmpty()) {
            return Result.fail("店铺类型不存在");
        }
        //5.将店铺类型缓存到Redis存中
        stringRedisTemplate.opsForValue().set(key, JSONUtil.toJsonStr(shopTypeList));
        //6.返回查询到的店铺类型列表
        return Result.ok(shopTypeList);
    }
}