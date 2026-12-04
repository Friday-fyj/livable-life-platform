package com.yiju.service;

import com.yiju.dto.Result;
import com.yiju.entity.ShopType;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * 店铺类型服务接口
 */
public interface IShopTypeService extends IService<ShopType> {

    Result queryShopType();
}
