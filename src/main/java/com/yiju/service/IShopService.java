package com.yiju.service;

import com.yiju.dto.Result;
import com.yiju.entity.Shop;
import com.baomidou.mybatisplus.extension.service.IService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

/**
 * 商铺服务接口
 */
public interface IShopService extends IService<Shop> {

    Result queryById(Long id);

    Result update(Shop shop);

    Result queryShopByType(Integer typeId, Integer current, Double x, Double y);

//    void saveShop2Redis(Long id, Long expireSeconds) throws InterruptedException;
}