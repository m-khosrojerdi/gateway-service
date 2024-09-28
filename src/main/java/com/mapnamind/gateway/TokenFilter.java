package com.mapnamind.gateway;

import com.google.gson.Gson;
import com.mapnamind.common.configuration.JwtConfig;
import com.mapnamind.web.view.ResponseBody;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import static com.mapnamind.common.util.Constant.AUTHORIZE_URL;

@Slf4j
@Component
public class TokenFilter extends AbstractGatewayFilterFactory<GatewayConfig> {

    private final Gson gson = new Gson();
    private final WebClient webClient;
    private final JwtConfig jwtConfig;

    public TokenFilter(WebClient.Builder webClientBuilder, JwtConfig jwtConfig) {
        super(GatewayConfig.class);
        this.webClient = webClientBuilder.build();
        this.jwtConfig = jwtConfig;
    }

    @Override
    public GatewayFilter apply(GatewayConfig config) {
        return (exchange, chain) ->
                webClient.method(HttpMethod.GET)
                        .uri(
                                UriComponentsBuilder.fromUri(exchange.getRequest().getURI())
                                        .host("user-svc")
                                        .port(-1)
                                        .replacePath(AUTHORIZE_URL)
                                        .build()
                                        .toUri()
                        )
                        .headers(httpHeaders -> {
                            httpHeaders.add(jwtConfig.name().token(), exchange.getRequest().getHeaders().getFirst(jwtConfig.name().token()));
                            httpHeaders.add(jwtConfig.name().refreshToken(), exchange.getRequest().getHeaders().getFirst(jwtConfig.name().refreshToken()));
                        })
                        .retrieve()
                        .bodyToMono(ResponseBody.class)
                        .flatMap(response -> {
                            if (response.getCode().equals(HttpStatus.OK.value())) {
                                return chain.filter(exchange);
                            } else {
                                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                                return exchange.getResponse().writeWith(
                                        Mono.just(exchange.getResponse().bufferFactory().wrap(gson.toJson(response).getBytes())));
                            }
                        });
    }

    @Override
    public String name() {
        return "TokenFilter";
    }

}
