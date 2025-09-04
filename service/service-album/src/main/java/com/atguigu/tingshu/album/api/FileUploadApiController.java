package com.atguigu.tingshu.album.api;

import com.atguigu.tingshu.album.config.MinioConstantProperties;
import com.atguigu.tingshu.common.result.Result;
import io.minio.*;
import io.minio.errors.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

@Tag(name = "上传管理接口")
@RestController
@RequestMapping("api/album")
public class FileUploadApiController {

    @Autowired
    private MinioConstantProperties minioConstantProperties;

    @PostMapping("fileUpload")
    public Result<String> fileUpload(MultipartFile file) {

        try {
            // 1.初始化minIO客户端：连接上minIO，设置连接参数
            MinioClient minioClient = MinioClient.builder().endpoint(this.minioConstantProperties.getEndpointUrl())
                    .credentials(this.minioConstantProperties.getAccessKey(), this.minioConstantProperties.getSecretKey())
                    .build();

            // 2.判断桶是否存在，不存在则创建桶
            if (!minioClient.bucketExists(BucketExistsArgs.builder()
                    .bucket(this.minioConstantProperties.getBucketName()).build())) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(this.minioConstantProperties.getBucketName()).build());
            }

            // 3.文件上传
            String fileName = UUID.randomUUID().toString() + "." + FilenameUtils.getExtension(file.getOriginalFilename());
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(this.minioConstantProperties.getBucketName())
                    .stream(file.getInputStream(), file.getSize(), -1)
                    .object(fileName)
                    .contentType(file.getContentType())
                    .build());

            // 4.返回图片的访问地址
            String url = this.minioConstantProperties.getEndpointUrl() + "/" + this.minioConstantProperties.getBucketName() + "/" + fileName;
            System.out.println(url);
            return Result.ok(url);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
