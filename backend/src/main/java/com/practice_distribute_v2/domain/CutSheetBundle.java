package com.practice_distribute_v2.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("cut_sheet_bundle")
public class CutSheetBundle {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String cutSheetId;
    /** 多客户场景下扎货归属客户 */
    private Long customerId;
    private Integer bundleNo;
    private Integer size;
    /** 生成时原始尺码（未归位） */
    private Integer originSize;
    /** 归位后的目标尺码（改码后，空表示未归位） */
    private Integer targetSize;
    private Integer pieces;
    private Integer clothIndex;
    private Boolean isSplit;
}
