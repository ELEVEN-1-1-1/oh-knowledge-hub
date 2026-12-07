package com.oh.knowledgehub.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("t_system_changelog")
public class SystemChangelog {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String type;       // fix / feat / refactor / deploy
    private String title;
    private String description;
    private String filesChanged;
    private String commitHash;
    private LocalDateTime deployedAt;
}
