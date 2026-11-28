package com.nureal.ide.execucao;

import com.nureal.ide.resultados.grade.ResultTableModel;

/**
 * Resultado de um statement: grade (model != null) ou mensagem (update/erro).
 */
public record QueryResult(String title, String sql, ResultTableModel model, String message, boolean error,
		long execMs, long fetchMs, SqlExecutionEngine.ResultCursor cursor) {
	static QueryResult grid(String title, String sql, ResultTableModel model, long execMs, long fetchMs,
			SqlExecutionEngine.ResultCursor cursor) {
		return new QueryResult(title, sql, model, null, false, execMs, fetchMs, cursor);
	}

	static QueryResult message(String title, String sql, String message, boolean error, long execMs) {
		return new QueryResult(title, sql, null, message, error, execMs, 0L, null);
	}
}
