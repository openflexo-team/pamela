/**
 * 
 * Copyright (c) 2013-2014, Openflexo
 * Copyright (c) 2012-2012, AgileBirds
 * 
 * This file is part of Pamela-core, a component of the software infrastructure 
 * developed at Openflexo.
 * 
 * 
 * Openflexo is dual-licensed under the European Union Public License (EUPL, either 
 * version 1.1 of the License, or any later version ), which is available at 
 * https://joinup.ec.europa.eu/software/page/eupl/licence-eupl
 * and the GNU General Public License (GPL, either version 3 of the License, or any 
 * later version), which is available at http://www.gnu.org/licenses/gpl.html .
 * 
 * You can redistribute it and/or modify under the terms of either of these licenses
 * 
 * If you choose to redistribute it and/or modify under the terms of the GNU GPL, you
 * must include the following additional permission.
 *
 *          Additional permission under GNU GPL version 3 section 7
 *
 *          If you modify this Program, or any covered work, by linking or 
 *          combining it with software containing parts covered by the terms 
 *          of EPL 1.0, the licensors of this Program grant you additional permission
 *          to convey the resulting work. * 
 * 
 * This software is distributed in the hope that it will be useful, but WITHOUT ANY 
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A 
 * PARTICULAR PURPOSE. 
 *
 * See http://www.openflexo.org/license.html for details.
 * 
 * 
 * Please contact Openflexo (openflexo-contacts@openflexo.org)
 * or visit www.openflexo.org if you need additional information.
 * 
 */

package org.openflexo.pamela.factory;

import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Computes the optimal assignment between the rows and the columns of a matrix: each row is assigned to at most one column, each column to
 * at most one row, and the total gain is maximal. Between assignments of equal gain, the one of maximal total preference is retained: a
 * preference never makes up for a gain, however small (Hungarian algorithm in cubic time, on pairs of numbers compared in that order).
 */
class OptimalAssignment {

	/** The gain of a pair that must not be assigned */
	static final double FORBIDDEN = Double.NEGATIVE_INFINITY;

	/** Two sums of gains closer than this are equal: only the rounding of their computation differs */
	private static final double PRECISION = 1e-9;

	private OptimalAssignment() {
	}

	/**
	 * @param gains
	 *            the gain of each pair (row, column), compared to leaving both without assignment, or {@link #FORBIDDEN}
	 * @param preferences
	 *            the preference of each pair (row, column)
	 * @param columns
	 *            the number of columns (a matrix without rows does not tell it)
	 * @return for each row, the column it is assigned to, or -1
	 */
	static int[] compute(double[][] gains, double[][] preferences, int columns) {
		int[] returned = new int[gains.length];
		Arrays.fill(returned, -1);
		// Only the rows and the columns that may be assigned take part: the time is cubic, and most lists have few objects to match
		int[] usefulRows = IntStream.range(0, gains.length)
				.filter(row -> IntStream.range(0, columns).anyMatch(c -> gains[row][c] != FORBIDDEN)).toArray();
		int[] usefulColumns = IntStream.range(0, columns).filter(c -> Arrays.stream(usefulRows).anyMatch(row -> gains[row][c] != FORBIDDEN))
				.toArray();
		if (usefulRows.length == 0) {
			return returned;
		}

		// The matrix is completed to a square one, where a row assigned to a column that is forbidden or added is not assigned: no gain, no
		// preference. Rows and columns are numbered from 1, 0 stands for none.
		int size = Math.max(usefulRows.length, usefulColumns.length);
		double[][] costs = new double[size + 1][size + 1];
		double[][] secondaryCosts = new double[size + 1][size + 1];
		for (int i = 0; i < usefulRows.length; i++) {
			for (int j = 0; j < usefulColumns.length; j++) {
				if (gains[usefulRows[i]][usefulColumns[j]] != FORBIDDEN) {
					costs[i + 1][j + 1] = -gains[usefulRows[i]][usefulColumns[j]];
					secondaryCosts[i + 1][j + 1] = -preferences[usefulRows[i]][usefulColumns[j]];
				}
			}
		}

		int[] rowOfColumn = solve(costs, secondaryCosts, size);
		for (int c = 1; c <= usefulColumns.length; c++) {
			int row = rowOfColumn[c] - 1;
			if (row < usefulRows.length && gains[usefulRows[row]][usefulColumns[c - 1]] != FORBIDDEN) {
				returned[usefulRows[row]] = usefulColumns[c - 1];
			}
		}
		return returned;
	}

	private static int[] solve(double[][] costs, double[][] secondaryCosts, int size) {
		double[] rowPotential = new double[size + 1], secondaryRowPotential = new double[size + 1];
		double[] columnPotential = new double[size + 1], secondaryColumnPotential = new double[size + 1];
		int[] rowOfColumn = new int[size + 1];
		int[] previousColumn = new int[size + 1];

		for (int row = 1; row <= size; row++) {
			// Look for the shortest augmenting path from this row to a free column
			rowOfColumn[0] = row;
			int column = 0;
			double[] slack = new double[size + 1], secondarySlack = new double[size + 1];
			Arrays.fill(slack, Double.POSITIVE_INFINITY);
			boolean[] visited = new boolean[size + 1];
			do {
				visited[column] = true;
				int currentRow = rowOfColumn[column];
				int nextColumn = 0;
				double delta = Double.POSITIVE_INFINITY, secondaryDelta = 0;
				for (int c = 1; c <= size; c++) {
					if (!visited[c]) {
						double cost = costs[currentRow][c] - rowPotential[currentRow] - columnPotential[c];
						double secondaryCost = secondaryCosts[currentRow][c] - secondaryRowPotential[currentRow] - secondaryColumnPotential[c];
						if (isLess(cost, secondaryCost, slack[c], secondarySlack[c])) {
							slack[c] = cost;
							secondarySlack[c] = secondaryCost;
							previousColumn[c] = column;
						}
						if (isLess(slack[c], secondarySlack[c], delta, secondaryDelta)) {
							delta = slack[c];
							secondaryDelta = secondarySlack[c];
							nextColumn = c;
						}
					}
				}
				for (int c = 0; c <= size; c++) {
					if (visited[c]) {
						rowPotential[rowOfColumn[c]] += delta;
						secondaryRowPotential[rowOfColumn[c]] += secondaryDelta;
						columnPotential[c] -= delta;
						secondaryColumnPotential[c] -= secondaryDelta;
					}
					else {
						slack[c] -= delta;
						secondarySlack[c] -= secondaryDelta;
					}
				}
				column = nextColumn;
			} while (rowOfColumn[column] != 0);
			// Change the assignments along that path
			while (column != 0) {
				rowOfColumn[column] = rowOfColumn[previousColumn[column]];
				column = previousColumn[column];
			}
		}
		return rowOfColumn;
	}

	private static boolean isLess(double cost1, double secondaryCost1, double cost2, double secondaryCost2) {
		return cost1 < cost2 - PRECISION || (cost1 <= cost2 + PRECISION && secondaryCost1 < secondaryCost2 - PRECISION);
	}
}
