--比较线程标识和锁中的标识是否一致
--key类型的参数是keys[],其他类型的参数是args[]
if (redis.call("get", KEYS[1]) == ARGV[1]) then
    --释放锁
    return redis.call("del", KEYS[1])
end
return 0