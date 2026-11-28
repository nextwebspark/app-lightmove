package app.lightmove.api.core.capability;

import org.aopalliance.intercept.MethodInterceptor;
import org.springframework.aop.Advisor;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.annotation.AnnotationMatchingPointcut;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Role;

/**
 * Puts {@link CapabilityGate} around every {@link Capability} method. An infrastructure advisor, as method security's
 * are, so the auto-proxy creator applies it; the gate itself is looked up on the first call, never at startup, so its
 * dependencies stay eligible for their own proxies.
 */
@Configuration(proxyBeanMethods = false)
class CapabilityConfig {

    @Bean
    @Role(BeanDefinition.ROLE_INFRASTRUCTURE)
    static Advisor capabilityAdvisor(ObjectProvider<CapabilityGate> gate) {
        MethodInterceptor interceptor = invocation -> gate.getObject().invoke(invocation);
        return new DefaultPointcutAdvisor(AnnotationMatchingPointcut.forMethodAnnotation(Capability.class),
                interceptor);
    }
}
