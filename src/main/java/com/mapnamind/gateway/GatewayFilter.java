package com.mapnamind.gateway;

import com.google.gson.Gson;
import com.mapnamind.common.configuration.JwtConfig;
import com.mapnamind.web.aspect.MindLogger;
import com.mapnamind.web.filter.MindFilter;
import com.mapnamind.web.util.HttpRequest;
import com.mapnamind.web.view.ResponseEntityTemplate;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletRequestWrapper;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.IOUtils;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;
import org.springframework.web.multipart.support.StandardServletMultipartResolver;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;
import java.util.Map;
import java.util.regex.Matcher;

import static com.mapnamind.common.util.Constant.*;

/**
 * The `ProxyFilter` class is a filter that intercepts incoming requests and acts as a proxy for routing them to
 * different services based on the configuration. It implements the `Filter` interface and provides methods to
 * handle request interception, processing, and forwarding.
 *
 * <p>The filter performs the following tasks:
 * - Checks if a request should be intercepted based on the configured routes.
 * - Processes intercepted requests by sending them to the appropriate service using Eureka client and RestTemplate.
 * - Forwards non-intercepted requests to the next filter in the chain.
 * - Handles exceptions that may occur during request processing.
 *
 * <p>The `ProxyFilter` requires the following dependencies to be injected:
 * - `EurekaClient`: Used to resolve the services' URLs based on the configured routes.
 * - `ProxyConfig`: Provides the configuration for route mapping.
 * - `Gson`: JSON serialization/deserialization library for converting request/response bodies.
 * - `ResponseEntityTemplate`: Template for constructing response entities.
 *
 * <p>This class is annotated with `@Slf4j` for logging capabilities and `@Component` for Spring component scanning.
 * It also uses the `@RequiredArgsConstructor` annotation to generate a constructor with the required dependencies.
 *
 * @author Mohammad Khosrojerdi khosrojerdi.mohammad@gmail.com
 * @since 1.0
 */

@Slf4j
@Component
@RequiredArgsConstructor
public class GatewayFilter extends MindFilter {

    /**
     * The configuration for route mapping.
     */
    private final GatewayConfig config;
    private final Gson gson;
    private final ResponseEntityTemplate responseEntityTemplate;
    private final MindLogger logger;
    private final JwtConfig jwtConfig;

    @Override
    public ResponseEntityTemplate responseEntityTemplate() {
        return responseEntityTemplate;
    }

    /**
     * Retrieves the request body from the servlet request.
     *
     * @param request the servlet request
     * @return the request body
     */
    @Override
    public Object getRequestBody(HttpServletRequest request) {
        try {
            ServletRequestWrapper wrapperRequest = new ServletRequestWrapper(request);
            byte[] requestBodyBytes = IOUtils.toByteArray(wrapperRequest.getInputStream());
            return gson.fromJson(new String(requestBodyBytes), Object.class);
        } catch (IOException e) {
            log.error(e.getMessage(), e);
            return null;
        }
    }

    @Override
    public MindLogger logger() {
        return logger;
    }

    /**
     * Filters the incoming request.
     *
     * @param servletRequest  the servlet request
     * @param servletResponse the servlet response
     * @param chain           the filter chain
     */
    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain chain) {
        HttpServletRequest httpServletRequest = (HttpServletRequest) servletRequest;
        String requestURI = HttpRequest.getRequestURI(httpServletRequest);

        try {
            if (shouldInterceptRequest(requestURI)) {
                // Process intercepted request
                processInterceptedRequest(httpServletRequest, (HttpServletResponse) servletResponse);
                return;
            }

            // Continue with the chain
            servletRequest.getServletContext().getRequestDispatcher(requestURI).forward(servletRequest, servletResponse);
        } catch (Exception e) {
            handleException(httpServletRequest, (HttpServletResponse) servletResponse, e, requestURI);
        }
    }

    /**
     * Checks if the request is a multipart request.
     *
     * @param request the servlet request
     * @return true if the request is a multipart request, false otherwise
     */
    private boolean isMultipartRequest(HttpServletRequest request) {
        try {
            StandardServletMultipartResolver resolver = new StandardServletMultipartResolver();
            MultipartHttpServletRequest multipartRequest = resolver.resolveMultipart(request);
            return !multipartRequest.getFileMap().isEmpty() && multipartRequest.getFileMap().size() > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Retrieves the request body as a multi-value map.
     *
     * @param request the servlet request
     * @return the request body as a multi-value map
     */
    private MultiValueMap<String, Object> getBody(HttpServletRequest request) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        try {
            StandardServletMultipartResolver resolver = new StandardServletMultipartResolver();
            MultipartHttpServletRequest multipartRequest = resolver.resolveMultipart(request);
            if (!multipartRequest.getFileMap().isEmpty() && multipartRequest.getFileMap().size() > 0) {
                for (Map.Entry<String, MultipartFile> entry : multipartRequest.getFileMap().entrySet()) {
                    String key = entry.getKey();
                    MultipartFile file = entry.getValue();
                    try {
                        ByteArrayResource fileAsResource = new ByteArrayResource(file.getBytes()) {
                            @Override
                            public String getFilename() {
                                return file.getOriginalFilename();
                            }
                        };
                        body.add(key, fileAsResource);
                    } catch (IOException e) {
                        log.error(e.getMessage(), e);
                    }
                }
            }
        } catch (Exception e) {
            log.error(e.getMessage(), e);
        }
        return body;
    }

    /**
     * Checks if the request should be intercepted based on the configured routes.
     *
     * @param requestURI the request URI
     * @return true if the request should be intercepted, false otherwise
     */
    private boolean shouldInterceptRequest(String requestURI) {
        Matcher matcher = ROUTE_REGEX.matcher(requestURI);
        matcher.matches();
        matcher.group(ROUTE_GROUP_NAME);
        return config.getRoutes().containsKey(matcher.group(ROUTE_GROUP_NAME)) &&
                !requestURI.substring(1).contains("swagger-ui");
    }

    /**
     * Processes the intercepted request by sending it to the appropriate service.
     *
     * @param request  the intercepted request
     * @param response the servlet response
     * @throws IOException if an I/O error occurs during request processing
     */
    private void processInterceptedRequest(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String requestURI = HttpRequest.getRequestURI(request);
        HttpHeaders headers = new HttpHeaders();
        headers.setAcceptCharset(Collections.singletonList(StandardCharsets.UTF_8));

        Enumeration<String> headerNames = request.getHeaderNames();
        while (headerNames.hasMoreElements()) {
            String headerName = headerNames.nextElement();
            headers.set(headerName, request.getHeader(headerName));
            headers.add("Access-Control-Expose-Headers", headerName);
        }

        ResponseEntity<?> responseService = null;
        if (!(requestURI.contains("v3") || requestURI.contains("auth") || requestURI.contains("swagger"))) {
            responseService = restTemplate.exchange("http://user-svc/" + AUTHORIZE_URL,
                    HttpMethod.valueOf(request.getMethod()), createHttpEntity(request, headers), Object.class);
        }

        if (responseService == null || responseService.getStatusCode().is2xxSuccessful()) {
            String route = requestURI.split(SLASH)[1];
            String url = "http://" + config.getRoutes().get(route) + SLASH + getRequestPath(requestURI);

            UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromHttpUrl(url);
            Enumeration<String> parameterNames = request.getParameterNames();
            while (parameterNames.hasMoreElements()) {
                String paramName = parameterNames.nextElement();
                uriBuilder.queryParam(paramName, request.getParameter(paramName));
            }

            HttpEntity<?> entity = createHttpEntity(request, headers);
            responseService = restTemplate.exchange(uriBuilder.build().toUriString(),
                    HttpMethod.valueOf(request.getMethod()), entity, Object.class);
        }
        logger.log(request, responseService.getBody(), requestURI, responseService.getStatusCode().toString());
        respondWithResult(HttpRequest.initResponse(response), responseService, HttpStatus.valueOf(responseService.getStatusCode().value()),
                responseService.getBody() != null);
    }

    /**
     * Retrieves the request path from the request URI.
     *
     * @param requestURI the request URI
     * @return the request path
     */
    private String getRequestPath(String requestURI) {
        return (!requestURI.contains("api-docs") ?
                requestURI.substring(1) :
                requestURI.substring(requestURI.split(SLASH)[1].length() + 2));
    }

    /**
     * Creates an HttpEntity object from the servlet request and headers.
     *
     * @param request the servlet request
     * @param headers the request headers
     * @return the HttpEntity object
     */
    private HttpEntity<?> createHttpEntity(HttpServletRequest request, HttpHeaders headers) {
        if (isMultipartRequest(request)) {
            MultiValueMap<String, Object> body = getBody(request);
            return new HttpEntity<>(body, headers);
        } else {
            Object requestBody = getRequestBody(request);
            return new HttpEntity<>(requestBody, headers);
        }
    }

    /**
     * Responds to the client with the result of the intercepted request.
     *
     * @param response the HttpServletResponse object representing the servlet response
     * @param body     the response body object
     * @param status   the HTTP status code to set in the response
     * @param hasBody  flag indicating whether the response has a body
     * @throws IOException if an I/O error occurs while writing the response
     */
    private void respondWithResult(HttpServletResponse response, ResponseEntity<?> responseEntity, HttpStatus status, boolean hasBody) throws IOException {
        response.setStatus(status.value());
        responseEntity.getHeaders().forEach((key, values) -> {
            if (key.equals(jwtConfig.name().token()) || key.equals(jwtConfig.name().refreshToken()) ||
                    key.equals(jwtConfig.name().captcha()) || key.equals(jwtConfig.name().testCaptcha()) ||
                    key.equals("Access-Control-Expose-Headers")) {
                response.setHeader(key, String.join(", ", values));
            }
        });
        if (hasBody) {
            response.getWriter().write(gson.toJson(responseEntity.getBody()));
        }
    }

}

