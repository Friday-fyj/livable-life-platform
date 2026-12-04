package com.yiju;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

//开启AOP代理暴露，支持通过AopContext获取当前代理对象
@EnableAspectJAutoProxy(proxyTargetClass = true, exposeProxy = true)
@MapperScan("com.yiju.mapper")
@SpringBootApplication
public class YiJuApplication {

    public static void main(String[] args) {
        SpringApplication.run(YiJuApplication.class, args);
    }

}