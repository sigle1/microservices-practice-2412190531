package com.zjgsu.chr.gateway;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class IdentityHeaderFilter implements GlobalFilter, Ordered {
    @Override public int getOrder() { return -1; }
    @Override public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal().cast(JwtAuthenticationToken.class).map(auth -> exchange.mutate().request(
            exchange.getRequest().mutate().headers(h -> {
                h.remove("X-User-Id"); h.remove("X-User-Name"); h.remove("X-User-Role"); h.remove("X-User-Roles");
                h.set("X-User-Name", auth.getToken().getSubject());
                h.set("X-User-Role", auth.getToken().getClaimAsString("role"));
            }).build()).build()).defaultIfEmpty(exchange.mutate().request(exchange.getRequest().mutate().headers(h -> {
                h.remove("X-User-Id"); h.remove("X-User-Name"); h.remove("X-User-Role"); h.remove("X-User-Roles");
            }).build()).build()).flatMap(chain::filter);
    }
}
