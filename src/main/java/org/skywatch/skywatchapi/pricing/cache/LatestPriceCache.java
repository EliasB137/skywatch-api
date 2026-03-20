package org.skywatch.skywatchapi.pricing.cache;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.UUID;

@Component
public class LatestPriceCache {

    private final StringRedisTemplate redis; //this is how spring boot talks to reddis

    public LatestPriceCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    // example : if the root id is 123 then this method creates a key called latest_price:123
    private static String key(UUID routeId) {
        return "latest_price:" + routeId;
    }

    // TTL = time to live
    // ttl tells redis to keep theis price for 1 hour then automatically delete it
    public void put(UUID routeId, String json, Duration ttl) {
        redis.opsForValue().set(key(routeId), json, ttl);
    }

    public String get(UUID routeId) {
        return redis.opsForValue().get(key(routeId));
    }

    public void evict(UUID routeId) {
        redis.delete(key(routeId));
    }
}

// reddis caches the most resent price of a current route which is the most important info
// redis is a key-value store label and data

// StringReddisTemplate is used for storing JSON which is a long string

// Namespace by adding the prefix latest_price we creat a folder in redis in order to prevent collisoins
// a static function belongs to the class itself not a specific object .max() for example

// opsForValue() = operations for simple value it tells reddis we are doing a basic set command
// set(key, value, timeout)
//      key latest_price:UUID
//      json the actual price data
//      ttl time to live
//


// in the service logic if the get function returns null we know that it is time to call the api
