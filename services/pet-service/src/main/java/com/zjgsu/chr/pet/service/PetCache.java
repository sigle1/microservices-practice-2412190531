package com.zjgsu.chr.pet.service;

import com.zjgsu.chr.pet.model.Pet;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class PetCache {
    private static final Logger log = LoggerFactory.getLogger(PetCache.class);
    private final StringRedisTemplate redis;
    private final long ttlSeconds;
    public PetCache(StringRedisTemplate redis,
                    @org.springframework.beans.factory.annotation.Value("${petcare.cache.pet-ttl-seconds:1800}") long ttlSeconds) {
        if (ttlSeconds <= 0) throw new IllegalArgumentException("pet cache TTL must be positive");
        this.redis = redis;
        this.ttlSeconds = ttlSeconds;
    }
    private String key(Long id) { return "petcare:pet:" + id; }
    private String encode(String value) { return Base64.getEncoder().encodeToString(value.getBytes(StandardCharsets.UTF_8)); }
    private String decode(String value) { return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8); }
    private String versionKey(Long id) { return "petcare:pet-version:" + id; }
    public Pet getOrLoad(Long id, java.util.function.Supplier<Pet> loader) {
        String version;
        try {
            String value = redis.opsForValue().get(key(id));
            if (value != null) {
                String[] parts = value.split(":", -1);
                Pet pet = Pet.cached(id, Long.valueOf(parts[0]), decode(parts[1]), decode(parts[2]));
                log.info("PET_CACHE_HIT id={}", id); return pet;
            }
            version = redis.opsForValue().get(versionKey(id));
            if (version == null) version = "0";
            log.info("PET_CACHE_MISS id={}", id);
        } catch (RuntimeException e) {
            log.warn("PET_CACHE_READ_FAILED id={}", id, e); return loader.get();
        }
        Pet pet = loader.get();
        String value = pet.getOwnerId() + ":" + encode(pet.getName()) + ":" + encode(pet.getSpecies());
        try {
            var script = new org.springframework.data.redis.core.script.DefaultRedisScript<Long>(
                "if (redis.call('GET', KEYS[2]) or '0') == ARGV[1] then return redis.call('SET', KEYS[1], ARGV[2], 'EX', ARGV[3]) and 1 else return 0 end", Long.class);
            redis.execute(script, java.util.List.of(key(id), versionKey(id)), version, value, Long.toString(ttlSeconds));
        } catch (RuntimeException e) { log.warn("PET_CACHE_WRITE_FAILED id={}", id, e); }
        return pet;
    }
    public void evict(Long id) {
        try {
            var script = new org.springframework.data.redis.core.script.DefaultRedisScript<Long>(
                "redis.call('INCR', KEYS[2]); return redis.call('DEL', KEYS[1])", Long.class);
            redis.execute(script, java.util.List.of(key(id), versionKey(id)));
            log.info("PET_CACHE_EVICT id={}", id);
        } catch (RuntimeException e) { log.warn("PET_CACHE_EVICT_FAILED id={}", id, e); }
    }
}
