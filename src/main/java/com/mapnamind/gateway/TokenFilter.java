package com.mapnamind.gateway;

import com.google.gson.Gson;
import com.mapnamind.web.view.ResponseBody;
import io.netty.resolver.DefaultAddressResolverGroup;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;

import static com.mapnamind.common.util.Constant.AUTHORIZE_URL;

@Slf4j
@Component
public class TokenFilter extends AbstractGatewayFilterFactory<GatewayConfig> {

    private final Gson gson = new Gson();
    private final WebClient webClient;
    private final GatewayConfig gatewayConfig;

    public TokenFilter(WebClient.Builder webClientBuilder, GatewayConfig gatewayConfig) {
        super(GatewayConfig.class);
        this.webClient = webClientBuilder.build();
        this.gatewayConfig = gatewayConfig;
    }

    @Override
    public GatewayFilter apply(GatewayConfig config) {
        return (exchange, chain) -> {
            // Modify the request headers by creating a new ServerHttpRequest
            ServerHttpRequest modifiedRequest = exchange.getRequest().mutate()
                    .header("Host", "user-svc") // Add or replace the 'Host' header
                    .build();

            return webClient.method(exchange.getRequest().getMethod())
                    .uri("http://user-svc" + AUTHORIZE_URL)
                    .headers(httpHeaders -> httpHeaders.addAll(modifiedRequest.getHeaders()))
                    .retrieve()
                    .bodyToMono(ResponseBody.class)
                    .flatMap(response -> {
                        if (response.getCode().equals(HttpStatus.OK.value())) {
                            return chain.filter(exchange);
                        } else {
                            exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                            return exchange.getResponse().writeWith(
                                    Mono.just(exchange.getResponse().bufferFactory().wrap(gson.toJson(response).getBytes())));
//                            return exchange.getResponse().setComplete();
                        }
                    });
        };
    }

    @Override
    public String name() {
        return "TokenFilter";
    }

}
