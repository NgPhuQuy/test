package com.eeasyshopping.shopservice.service;

import com.eeasyshopping.shopservice.common.ApiException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Service
public class MinioStorageService {

    private static final Logger LOG = LoggerFactory.getLogger(MinioStorageService.class);
    private static final DateTimeFormatter AMZ_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_STAMP_FORMAT =
            DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC);

    private final RestClient restClient;
    private final String endpoint;
    private final String publicBaseUrl;
    private final String accessKey;
    private final String secretKey;
    private final String bucket;
    private final String region;

    @Autowired
    public MinioStorageService(
            @Value("${app.s3.endpoint:http://localhost:9000}") String endpoint,
            @Value("${app.s3.public-base-url:http://localhost:9000/eeasyshopping-media}") String publicBaseUrl,
            @Value("${app.s3.access-key:minioadmin}") String accessKey,
            @Value("${app.s3.secret-key:change_me_minio}") String secretKey,
            @Value("${app.s3.bucket:eeasyshopping-media}") String bucket,
            @Value("${app.s3.region:auto}") String region
    ) {
        this(RestClient.builder().build(), endpoint, publicBaseUrl, accessKey, secretKey, bucket, region);
    }

    MinioStorageService(
            RestClient restClient,
            String endpoint,
            String publicBaseUrl,
            String accessKey,
            String secretKey,
            String bucket,
            String region
    ) {
        this.restClient = restClient;
        this.endpoint = trimTrailingSlash(endpoint);
        this.publicBaseUrl = trimTrailingSlash(publicBaseUrl);
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.bucket = bucket;
        this.region = region;
    }

    public String upload(String objectKey, byte[] content, String contentType) {
        String normalizedKey = objectKey.startsWith("/") ? objectKey.substring(1) : objectKey;
        Instant now = Instant.now();
        String amzDate = AMZ_DATE_FORMAT.format(now);
        String dateStamp = DATE_STAMP_FORMAT.format(now);
        String payloadHash = sha256Hex(content);

        URI endpointUri = URI.create(endpoint);
        String host = resolveHostHeader(endpointUri);
        String canonicalUri = buildCanonicalUri(endpointUri.getPath(), normalizedKey);
        String canonicalHeaders = "host:" + host + "\n"
                + "x-amz-content-sha256:" + payloadHash + "\n"
                + "x-amz-date:" + amzDate + "\n";
        String signedHeaders = "host;x-amz-content-sha256;x-amz-date";

        String canonicalRequest = "PUT\n"
                + canonicalUri + "\n"
                + "\n"
                + canonicalHeaders + "\n"
                + signedHeaders + "\n"
                + payloadHash;

        String credentialScope = dateStamp + "/" + region + "/s3/aws4_request";
        String stringToSign = "AWS4-HMAC-SHA256\n"
                + amzDate + "\n"
                + credentialScope + "\n"
                + sha256Hex(canonicalRequest.getBytes(StandardCharsets.UTF_8));

        byte[] signingKey = deriveSigningKey(secretKey, dateStamp, region, "s3");
        String signature = hex(hmacSha256(signingKey, stringToSign));

        String authorization = "AWS4-HMAC-SHA256 Credential=" + accessKey + "/" + credentialScope
                + ", SignedHeaders=" + signedHeaders
                + ", Signature=" + signature;

        String targetUrl = endpoint + "/" + bucket + "/" + encodePath(normalizedKey);
        MediaType mediaType = MediaType.parseMediaType(
                contentType == null || contentType.isBlank() ? MediaType.APPLICATION_OCTET_STREAM_VALUE : contentType
        );

        try {
            restClient.put()
                    .uri(targetUrl)
                    .contentType(mediaType)
                    .header("x-amz-content-sha256", payloadHash)
                    .header("x-amz-date", amzDate)
                    .header("Authorization", authorization)
                    .body(content)
                    .retrieve()
                    .toBodilessEntity();
            return publicBaseUrl + "/" + normalizedKey;
        } catch (RestClientException ex) {
            LOG.error("Failed to upload objectKey={} to MinIO endpoint={}", normalizedKey, endpoint, ex);
            throw ApiException.serviceUnavailable("Không thể tải tệp lên hệ thống lưu trữ.");
        }
    }

    private String resolveHostHeader(URI uri) {
        if (uri.getPort() > 0) {
            return uri.getHost() + ":" + uri.getPort();
        }
        return uri.getHost();
    }

    private String buildCanonicalUri(String basePath, String normalizedKey) {
        String prefix = (basePath == null || basePath.equals("/") || basePath.isBlank())
                ? ""
                : trimTrailingSlash(basePath);
        return prefix + "/" + encodePathSegment(bucket) + "/" + encodePath(normalizedKey);
    }

    private String encodePath(String path) {
        String[] segments = path.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) {
                sb.append('/');
            }
            sb.append(encodePathSegment(segments[i]));
        }
        return sb.toString();
    }

    private String encodePathSegment(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8)
                .replace("+", "%20")
                .replace("*", "%2A")
                .replace("%7E", "~");
    }

    private byte[] deriveSigningKey(String key, String dateStamp, String regionName, String serviceName) {
        byte[] kSecret = ("AWS4" + key).getBytes(StandardCharsets.UTF_8);
        byte[] kDate = hmacSha256(kSecret, dateStamp);
        byte[] kRegion = hmacSha256(kDate, regionName);
        byte[] kService = hmacSha256(kRegion, serviceName);
        return hmacSha256(kService, "aws4_request");
    }

    private byte[] hmacSha256(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", ex);
        }
    }

    private String sha256Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return hex(md.digest(data));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute SHA-256", ex);
        }
    }

    private String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    private String trimTrailingSlash(String value) {
        if (value == null) {
            return "";
        }
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }
}
