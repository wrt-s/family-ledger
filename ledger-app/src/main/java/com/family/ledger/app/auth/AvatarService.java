package com.family.ledger.app.auth;

import com.family.ledger.app.auth.entity.SysUser;
import com.family.ledger.app.auth.mapper.SysUserMapper;
import com.family.ledger.common.BizException;
import com.family.ledger.common.ResultCode;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

/**
 * 用户头像：文件落在本地目录，sys_user.avatar（VARCHAR(255)）只存短路径。
 */
@Service
public class AvatarService {

    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final String PUBLIC_PREFIX = "/api/public/avatars/";

    private final SysUserMapper userMapper;
    private final Path avatarDir;

    public AvatarService(SysUserMapper userMapper,
                         @Value("${app.avatar.dir:./data/avatars}") String dir) {
        this.userMapper = userMapper;
        this.avatarDir = Paths.get(dir).toAbsolutePath().normalize();
    }

    @PostConstruct
    public void init() throws IOException {
        Files.createDirectories(avatarDir);
    }

    public String updateAvatar(Long userId, String imageBase64) {
        if (userId == null) {
            throw new BizException(ResultCode.UNAUTHORIZED);
        }
        byte[] bytes = decodeImage(imageBase64);
        String ext = sniffExt(bytes);
        String filename = userId + "-" + UUID.randomUUID().toString().replace("-", "") + ext;
        Path dest = avatarDir.resolve(filename).normalize();
        if (!dest.startsWith(avatarDir)) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "图片无效");
        }
        try {
            Files.write(dest, bytes);
        } catch (IOException e) {
            throw new BizException(ResultCode.SERVER_ERROR.getCode(), "头像保存失败");
        }
        String publicPath = PUBLIC_PREFIX + filename;
        SysUser user = userMapper.selectById(userId);
        if (user == null) {
            try { Files.deleteIfExists(dest); } catch (IOException ignored) { }
            throw new BizException(ResultCode.NOT_FOUND);
        }
        String old = user.getAvatar();
        user.setAvatar(publicPath);
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        deleteOld(old, filename);
        return publicPath;
    }

    public Path resolvePublicFile(String filename) {
        if (filename == null || !filename.matches("[A-Za-z0-9._-]+")) {
            throw new BizException(ResultCode.PARAM_ERROR);
        }
        Path path = avatarDir.resolve(filename).normalize();
        if (!path.startsWith(avatarDir) || !Files.isRegularFile(path)) {
            throw new BizException(ResultCode.NOT_FOUND);
        }
        return path;
    }

    private byte[] decodeImage(String imageBase64) {
        if (imageBase64 == null) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "请选择头像图片");
        }
        String s = imageBase64.trim();
        int comma = s.indexOf(',');
        if (comma >= 0) {
            s = s.substring(comma + 1);
        }
        s = s.replaceAll("\\s+", "");
        if (s.isEmpty()) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "请选择头像图片");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(s);
        } catch (IllegalArgumentException e) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "图片无效");
        }
        if (bytes.length < 32) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "图片无效");
        }
        if (bytes.length > MAX_BYTES) {
            throw new BizException(ResultCode.PARAM_ERROR.getCode(), "头像不能超过 2MB，请压缩后再试");
        }
        return bytes;
    }

    private static String sniffExt(byte[] bytes) {
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47) {
            return ".png";
        }
        throw new BizException(ResultCode.PARAM_ERROR.getCode(), "仅支持 JPG 或 PNG 头像");
    }

    private void deleteOld(String oldPath, String keepFilename) {
        if (oldPath == null || !oldPath.startsWith(PUBLIC_PREFIX)) {
            return;
        }
        String name = oldPath.substring(PUBLIC_PREFIX.length());
        int q = name.indexOf('?');
        if (q >= 0) name = name.substring(0, q);
        if (name.isEmpty() || name.equals(keepFilename) || !name.matches("[A-Za-z0-9._-]+")) {
            return;
        }
        Path old = avatarDir.resolve(name).normalize();
        if (old.startsWith(avatarDir)) {
            try { Files.deleteIfExists(old); } catch (IOException ignored) { }
        }
    }
}