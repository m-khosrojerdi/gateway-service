package com.mapnamind.gateway;

import com.google.gson.Gson;
import com.mapnamind.web.view.ResponseBody;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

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
            HttpHeaders headers = exchange.getRequest().getHeaders();

            return webClient.method(exchange.getRequest().getMethod())
                    .uri("http://" + gatewayConfig.getRoutes().get("user") + AUTHORIZE_URL)
                    .headers(httpHeaders -> httpHeaders.addAll(headers))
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
