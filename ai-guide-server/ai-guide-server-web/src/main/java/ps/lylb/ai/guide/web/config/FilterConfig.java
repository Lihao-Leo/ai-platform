package ps.lylb.ai.guide.web.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ps.lylb.ai.guide.web.filter.TraceContextFilter;

import javax.servlet.Filter;

/**
 * 过滤器注册
 */
@Configuration
public class FilterConfig {

    @Bean
    public FilterRegistrationBean<Filter> traceContextFilterRegistration(TraceContextFilter filter) {
        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("/*");
        registration.setOrder(Integer.MIN_VALUE);
        registration.setName("traceContextFilter");
        return registration;
    }

    @Bean
    public TraceContextFilter traceContextFilter() {
        return new TraceContextFilter();
    }
}
