package com.weshape.backend.report.store;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.net.URI;
import java.util.Optional;

/**
 * The reports kept in a Cloudflare R2 bucket through its S3-compatible API (decided with Gál Timea,
 * 2026-12-15). The bucket is in the EU jurisdiction, as the reports hold home addresses.
 */
public class R2ReportStore implements ReportStore {

    private final S3Client s3;
    private final String bucket;

    public R2ReportStore(String endpoint, String accessKeyId, String secretAccessKey, String bucket) {
        this.bucket = bucket;
        this.s3 = S3Client.builder()
                .endpointOverride(URI.create(endpoint))
                // R2 ignores the region, but the SDK needs one; "auto" is what Cloudflare documents.
                .region(Region.of("auto"))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKeyId, secretAccessKey)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    static String key(String reportNumber) {
        return "reports/" + reportNumber + ".pdf";
    }

    @Override
    public Optional<byte[]> get(String reportNumber) {
        try {
            return Optional.of(s3.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(key(reportNumber)).build())
                    .asByteArray());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        }
    }

    @Override
    public void put(String reportNumber, byte[] pdf) {
        s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key(reportNumber)).contentType("application/pdf").build(),
                RequestBody.fromBytes(pdf));
    }
}
