package com.aierp.module.ai.dsl;

import com.aierp.common.exception.BizException;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Getter
@Setter
public class QueryResult {

    private List<String> columns;
    private List<Map<String, Object>> rows;
    private int rowCount;
    private List<SourceRef> sources;
    private String calc;

    @Getter
    @Setter
    public static class SourceRef {
        private String table;
        private int rows;
        private LocalDateTime asOf;

        public SourceRef() {
        }

        public SourceRef(String table, int rows, LocalDateTime asOf) {
            this.table = table;
            this.rows = rows;
            this.asOf = asOf;
        }
    }
}
