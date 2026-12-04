package com.yiju.utils;

public interface Ilock {
    //尝试获取锁
    boolean tryLock(long tiomoutSec);
    //释放锁
    void unlock();
}
