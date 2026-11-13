package ps.lylb.ai.knowledge.util;

import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;

import java.util.HashSet;
import java.util.Set;

/**
 * Bean 属性拷贝工具
 */
public final class BeanHelper {

    private BeanHelper() {}

    /**
     * 获取对象中值为 null 的属性名数组
     */
    public static String[] getNullPropertyNames(Object source) {
        final BeanWrapper src = new BeanWrapperImpl(source);
        Set<String> emptyNames = new HashSet<>();
        for (java.beans.PropertyDescriptor pd : src.getPropertyDescriptors()) {
            if (src.getPropertyValue(pd.getName()) == null) {
                emptyNames.add(pd.getName());
            }
        }
        return emptyNames.toArray(new String[0]);
    }

    /**
     * 拷贝 source 中非 null 的属性到 target（忽略 null 值）
     */
    public static void copyNonNullProperties(Object source, Object target, String... ignoreProperties) {
        String[] nullNames = getNullPropertyNames(source);
        String[] combined = new String[nullNames.length + ignoreProperties.length];
        System.arraycopy(nullNames, 0, combined, 0, nullNames.length);
        System.arraycopy(ignoreProperties, 0, combined, nullNames.length, ignoreProperties.length);
        org.springframework.beans.BeanUtils.copyProperties(source, target, combined);
    }
}
