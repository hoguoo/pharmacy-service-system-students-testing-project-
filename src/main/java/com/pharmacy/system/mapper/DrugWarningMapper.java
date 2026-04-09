package com.pharmacy.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pharmacy.system.entity.DrugWarning;
import com.pharmacy.system.entity.vo.WarningTypeCountVO;
import org.apache.ibatis.annotations.MapKey;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;

/**
 * 药品库存预警Mapper（关联DrugWarning实体和drug_warning表）
 */
@Mapper
@SuppressWarnings("MyBatisMapperMethodReturnTypeCheck")
public interface DrugWarningMapper extends BaseMapper<DrugWarning> {

    /**
     * 按预警类型分组统计 - 返回List<Map>
     */
    List<Map<String, Object>> selectWarningTypeStatistics(@Param("drugId") Long drugId,
                                                          @Param("onlyUnprocessed") Boolean onlyUnprocessed);

    /**
     * 按处理状态统计 - 返回List<Map>
     */
    List<Map<String, Object>> selectProcessStatusStatistics(@Param("drugId") Long drugId,
                                                            @Param("warningType") Integer warningType);

    /**
     * 近期预警趋势统计 - 返回List<Map>
     */
    List<Map<String, Object>> selectRecentTrendStatistics(@Param("days") Integer days,
                                                          @Param("drugId") Long drugId);
    /**
     * 按预警类型分组统计
     * @param onlyUnprocessed 是否仅统计未处理
     * @return 统计列表
     */
    List<WarningTypeCountVO> countByType(@Param("onlyUnprocessed") boolean onlyUnprocessed);
}
