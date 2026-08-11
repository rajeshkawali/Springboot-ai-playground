package com.rajeshkawali.ai.caching;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;
import java.util.Map;

/**
 * Module 19 - Caching. Two Spring Cache abstraction caches, each backed by the same Redis
 * instance Module 3's "redis" chat-memory strategy already uses, but with deliberately
 * different TTLs reflecting how volatile each thing being cached actually is:
 * embeddings are a pure function of (model, text) and never go stale, so they get a long TTL;
 * chat responses can reasonably differ call-to-call even for an identical prompt (a real
 * production cache would usually skip caching non-deterministic LLM output at all, or cache
 * it briefly purely as a request-dedup mechanism - see docs/module-19-caching for the tradeoff).
 */
@Configuration
@EnableCaching
public class CachingConfig {

    public static final String EMBEDDING_CACHE = "embeddingCache";
    public static final String RESPONSE_CACHE = "responseCache";

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
        var jsonSerialization = RedisSerializationContext.SerializationPair
                .fromSerializer(new GenericJackson2JsonRedisSerializer());
        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(10))
                .serializeValuesWith(jsonSerialization);

        return RedisCacheManager.builder(connectionFactory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(Map.of(
                        EMBEDDING_CACHE, defaultConfig.entryTtl(Duration.ofHours(24)),
                        RESPONSE_CACHE, defaultConfig.entryTtl(Duration.ofMinutes(10))))
                .build();
    }
}
