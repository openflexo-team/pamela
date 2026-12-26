package org.openflexo.pamela.factory;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import org.junit.Test;

/** The optimal matching of the lists merged by updateWith() (PAMELA-D-18) */
public class OptimalAssignmentTest {

	private static final double NO = OptimalAssignment.FORBIDDEN;

	private static int[] compute(double[][] gains, int columns) {
		return OptimalAssignment.compute(gains, new double[gains.length][columns], columns);
	}

	/** The best pair is not a part of the best assignment */
	@Test
	public void bestPairIsNotTakenFirst() {
		assertArrayEquals(new int[] { 0, 1 }, compute(new double[][] { { 0.42, 0.28 }, { 0.43, 0.35 } }, 2));
	}

	@Test
	public void forbiddenPairsAreNotAssigned() {
		assertArrayEquals(new int[] { -1, 0 }, compute(new double[][] { { NO, NO }, { 0.1, NO } }, 2));
		assertArrayEquals(new int[] {}, compute(new double[0][0], 3));
		assertArrayEquals(new int[] { -1, -1 }, compute(new double[2][0], 0));
	}

	/** The preference decides between equal gains, and never against a gain, however small */
	@Test
	public void preferenceOnlyDecidesBetweenEqualGains() {
		double[][] preferences = { { 0, 1 }, { 1, 0 } };
		assertArrayEquals(new int[] { 1, 0 }, OptimalAssignment.compute(new double[][] { { 0.3, 0.3 }, { 0.3, 0.3 } }, preferences, 2));
		assertArrayEquals(new int[] { 0, 1 },
				OptimalAssignment.compute(new double[][] { { 0.300001, 0.3 }, { 0.3, 0.3 } }, preferences, 2));
		// A pair without gain is assigned when it is preferred to nothing
		assertArrayEquals(new int[] { 0 }, OptimalAssignment.compute(new double[][] { { 0 } }, new double[][] { { 1 } }, 1));
	}

	/** On small matrices of any shape, the total gain, then the total preference, are those that trying every assignment gives */
	@Test
	public void totalIsMaximal() {
		Random random = new Random(1);
		for (int run = 0; run < 3000; run++) {
			int rows = random.nextInt(6), columns = random.nextInt(6);
			double[][] gains = new double[rows][columns];
			double[][] preferences = new double[rows][columns];
			for (int i = 0; i < rows; i++) {
				for (int j = 0; j < columns; j++) {
					gains[i][j] = random.nextInt(3) == 0 ? NO : random.nextInt(4) / 10.0;
					preferences[i][j] = random.nextInt(10) / 10.0;
				}
			}
			int[] assignment = OptimalAssignment.compute(gains, preferences, columns);
			double gain = 0, preference = 0;
			Set<Integer> assigned = new HashSet<>();
			for (int i = 0; i < rows; i++) {
				if (assignment[i] != -1) {
					assertTrue(gains[i][assignment[i]] != NO);
					assertTrue("Column assigned twice", assigned.add(assignment[i]));
					gain += gains[i][assignment[i]];
					preference += preferences[i][assignment[i]];
				}
			}
			double[] best = best(gains, preferences, columns, 0, new HashSet<>());
			assertEquals(best[0], gain, 1e-6);
			assertEquals(best[1], preference, 1e-6);
		}
	}

	private static double[] best(double[][] gains, double[][] preferences, int columns, int row, Set<Integer> assigned) {
		if (row == gains.length) {
			return new double[] { 0, 0 };
		}
		double[] best = best(gains, preferences, columns, row + 1, assigned);
		for (int j = 0; j < columns; j++) {
			if (gains[row][j] != NO && assigned.add(j)) {
				double[] other = best(gains, preferences, columns, row + 1, assigned);
				double gain = gains[row][j] + other[0], preference = preferences[row][j] + other[1];
				if (gain > best[0] + 1e-9 || (gain > best[0] - 1e-9 && preference > best[1])) {
					best = new double[] { gain, preference };
				}
				assigned.remove(j);
			}
		}
		return best;
	}

	@Test(timeout = 20000)
	public void largeMatrix() {
		Random random = new Random(2);
		double[][] gains = new double[500][500];
		for (double[] row : gains) {
			for (int j = 0; j < row.length; j++) {
				row[j] = random.nextDouble();
			}
		}
		for (int column : compute(gains, 500)) {
			assertTrue(column != -1);
		}
	}

	/** As for a list of strings, whose elements are never matched: 30 s for 3000 of them when they take part in the algorithm */
	@Test(timeout = 10000)
	public void largeMatrixAlmostForbidden() {
		double[][] gains = new double[3000][3000];
		for (double[] row : gains) {
			Arrays.fill(row, NO);
		}
		gains[17][42] = 0.5;
		int[] assignment = compute(gains, 3000);
		assertEquals(42, assignment[17]);
		assertEquals(-1, assignment[42]);
	}
}
