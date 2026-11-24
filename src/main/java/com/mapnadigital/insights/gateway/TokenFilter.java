package com.mapnadigital.insights.gateway;

import com.google.gson.Gson;
import com.mapnadigital.insights.common.configuration.JwtConfig;
import com.mapnadigital.insights.web.dto.ResponseBody;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.util.Optional;
import java.util.regex.Pattern;

import static com.mapnadigital.insights.common.util.Constant.AUTHORIZE_URL;

@Slf4j
@Component
public class TokenFilter extends AbstractGatewayFilterFactory<GatewayConfig> {

    private final Gson gson = new Gson();
    private WebClient webClient;
    private final JwtConfig jwtConfig;
    private static final Pattern INVALID_PARAM_PATTERN = Pattern.compile("[^\\p{L}\\w&=]");

    public TokenFilter(JwtConfig jwtConfig) {
        super(GatewayConfig.class);
        this.webClient = WebClient.builder().build();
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
                                        .replaceQuery(null)
                                        .replacePath(AUTHORIZE_URL)
                                        .build()
                                        .toUri()
                        )
                        .headers(httpHeaders -> {
                            addIfPresent(httpHeaders, jwtConfig.name().token(),
                                    Optional.ofNullable(exchange.getRequest().getHeaders().getFirst(jwtConfig.name().token()))
                                            .orElse(exchange.getRequest().getHeaders().getFirst(jwtConfig.name().websocketToken())));
                            addIfPresent(httpHeaders, jwtConfig.name().refreshToken(),
                                    exchange.getRequest().getHeaders().getFirst(jwtConfig.name().refreshToken()));
                            addIfPresent(httpHeaders, "sys", exchange.getRequest().getHeaders().getFirst("sys"));
                            addIfPresent(httpHeaders, HttpHeaders.AUTHORIZATION,
                                    exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
                            /*Accept-Language*/
                        })
                        .retrieve()
                        .bodyToMono(ResponseBody.class)
                        .flatMap(response -> {
                            if (response.getCode().equals(HttpStatus.OK.value())) {
                                ServerHttpRequest request = exchange.getRequest();
                                // Create a new request with the modified URI
                                ServerHttpRequest newRequest = request.mutate()
                                        .uri(request.getURI())
                                        .build();

                                // Continue the chain with the new request
                                return chain.filter(exchange.mutate().request(newRequest).build());
                            } else {
                                exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
                                return exchange.getResponse().writeWith(
                                        Mono.just(exchange.getResponse().bufferFactory().wrap(gson.toJson(response).getBytes())));
                            }
                        });
    }

    private static void addIfPresent(HttpHeaders headers, String name, String value) {
        if (value != null && !value.isBlank()) {
            headers.add(name, value);
        }
    }

    @Override
    public String name() {
        return "TokenFilter";
    }

}
