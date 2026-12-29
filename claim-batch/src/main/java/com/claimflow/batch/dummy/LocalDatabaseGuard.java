package com.claimflow.batch.dummy;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.regex.Pattern;

import javax.sql.DataSource;

import org.springframework.stereotype.Component;

/**
 * 더미 데이터가 실제로 쓰는 DB에 들어가는 사고를 막는다.
 * .env가 Oracle Cloud를 가리키는 채로 실행하기 쉬워서, 주소가 로컬로 확인될 때만 허용한다.
 */
@Component
public class LocalDatabaseGuard {

    private static final Pattern LOCAL_URL =
            Pattern.compile("^jdbc:oracle:thin:@(//)?(localhost|127\\.0\\.0\\.1)[:/].*", Pattern.CASE_INSENSITIVE);

    private final DataSource dataSource;

    public LocalDatabaseGuard(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void requireLocal() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            if (!isLocal(connection.getMetaData().getURL())) {
                throw new IllegalStateException("더미 데이터는 로컬 DB에만 만들 수 있습니다. DB_URL을 확인하세요.");
            }
        }
    }

    static boolean isLocal(String url) {
        return url != null && LOCAL_URL.matcher(url).matches();
    }
}
