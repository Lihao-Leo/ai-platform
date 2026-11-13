package ps.lylb.ai.guide.biz.idempotent;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import ps.lylb.ai.guide.model.response.ChatResponse;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 幂等服务单测（fail-open：Redis 异常不阻断主链路）
 */
class IdempotentServiceTest {

    private IdempotentService idempotentService;

    private StringRedisTemplate stringRedisTemplate;

    private ValueOperations<String, String> valueOperations;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        stringRedisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        idempotentService = new IdempotentService();
        org.springframework.test.util.ReflectionTestUtils.setField(idempotentService,
                "stringRedisTemplate", stringRedisTemplate);
    }

    @Test
    void firstRequestAcquires() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(true);
        assertTrue(idempotentService.tryAcquire("m1"));
    }

    @Test
    void duplicateRequestRejected() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenReturn(false);
        assertFalse(idempotentService.tryAcquire("m1"));
    }

    @Test
    void failOpenWhenRedisDown() {
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenThrow(new RuntimeException("redis down"));
        assertTrue(idempotentService.tryAcquire("m1"));
    }

    @Test
    void resultCachedAndReplayed() {
        ChatResponse response = new ChatResponse();
        response.setMessageId("m1");
        response.setReply("hello");
        idempotentService.cacheResult("m1", response);
        verify(valueOperations).set(anyString(), anyString(), any(Duration.class));
        when(valueOperations.get(anyString())).thenReturn(null);
        assertNull(idempotentService.getCachedResult("m1"));
    }

    @Test
    void processingFlagReturned() {
        when(valueOperations.get(anyString())).thenReturn("PROCESSING");
        assertEquals("PROCESSING", idempotentService.getCachedResult("m1"));
    }
}
