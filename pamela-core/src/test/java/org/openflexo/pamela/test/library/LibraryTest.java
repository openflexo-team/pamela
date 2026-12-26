package org.openflexo.pamela.test.library;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;
import org.openflexo.pamela.PamelaMetaModel;
import org.openflexo.pamela.PamelaMetaModelLibrary;
import org.openflexo.pamela.exceptions.ModelDefinitionException;
import org.openflexo.pamela.factory.PamelaModelFactory;
import org.openflexo.pamela.model.ModelEntity;
import org.openflexo.pamela.validation.CompoundIssue;
import org.openflexo.pamela.validation.DefaultValidationModel;
import org.openflexo.pamela.validation.ValidationError;
import org.openflexo.pamela.validation.ValidationIssue;
import org.openflexo.pamela.validation.ValidationModel;
import org.openflexo.pamela.validation.ValidationReport;
import org.openflexo.toolbox.HasPropertyChangeSupport;

/**
 * Test PAMELA on Library-Book model
 * 
 * @author sylvain
 * 
 */
public class LibraryTest {

	/**
	 * Instantiate factory
	 */
	@Test
	public void testFactory() {

		try {
			PamelaModelFactory factory = new PamelaModelFactory(PamelaMetaModelLibrary.retrieveMetaModel(Library.class));

			ModelEntity<Library> libraryEntity = factory.getModelContext().getModelEntity(Library.class);
			ModelEntity<Book> bookEntity = factory.getModelContext().getModelEntity(Book.class);

			assertNotNull(libraryEntity);
			assertNotNull(bookEntity);

		} catch (ModelDefinitionException e) {
			e.printStackTrace();
			fail();
		}
	}

	/**
	 * Instantiate a Library with two books
	 */
	@Test
	public void testInstanciate() throws Exception {

		// Instantiate the meta-model
		// by computing the closure of concepts graph
		PamelaMetaModel pamelaMetaModel = PamelaMetaModelLibrary.retrieveMetaModel(Library.class);
		// Instantiate the factory
		PamelaModelFactory factory = new PamelaModelFactory(pamelaMetaModel);
		// Instantiate a Library
		Library myLibrary = factory.newInstance(Library.class);
		myLibrary.setName("My library");
		// Instantiate some Books
		Book myFirstBook = factory.newInstance(Book.class, "Lord of the ring");
		Book anOtherBook = factory.newInstance(Book.class, "Holy bible");
		myLibrary.addToBooks(myFirstBook);
		myLibrary.addToBooks(anOtherBook);

		ValidationModel validationModel = new DefaultValidationModel(pamelaMetaModel);
		ValidationReport validationReport = new ValidationReport(validationModel, myLibrary);
		System.out.println(validationReport.reportAsString());

		assertEquals(2, validationReport.getErrorsCount());
		// VALIDATION / ERROR: Book does not define ISBN code
		// VALIDATION / ERROR: Book does not define ISBN code

	}

	/**
	 * PAMELA-D-10: an issue listens to its object; the issues removed by a revalidation must stop listening, whether the object has an
	 * error (a book without ISBN) or the report is successful (the "consistency check ok" information on the root object)
	 */
	@Test
	public void testRevalidationLeavesNoListener() throws Exception {
		PamelaMetaModel pamelaMetaModel = PamelaMetaModelLibrary.retrieveMetaModel(Library.class);
		PamelaModelFactory factory = new PamelaModelFactory(pamelaMetaModel);
		Library myLibrary = factory.newInstance(Library.class);
		myLibrary.setName("My library");
		Book withoutISBN = factory.newInstance(Book.class, "Lord of the ring");
		myLibrary.addToBooks(withoutISBN);

		ValidationModel validationModel = new DefaultValidationModel(pamelaMetaModel);
		ValidationReport validationReport = new ValidationReport(validationModel, myLibrary);
		assertEquals(1, validationReport.getErrorsCount());
		int bookListeners = listenerCount(withoutISBN);
		for (int i = 0; i < 5; i++) {
			validationReport.revalidate();
		}
		assertEquals(1, validationReport.getErrorsCount());
		assertEquals("the errors of the book pile up its listeners", bookListeners, listenerCount(withoutISBN));

		withoutISBN.setISBN("978-0-261-10320-7");
		validationReport.revalidate();
		assertEquals(0, validationReport.getErrorsCount());
		int libraryListeners = listenerCount(myLibrary);
		for (int i = 0; i < 5; i++) {
			validationReport.revalidate();
		}
		assertEquals("the successful checks pile up the listeners of the root object", libraryListeners, listenerCount(myLibrary));
		assertTrue("the removed error still listens to the book", listenerCount(withoutISBN) < bookListeners);
	}

	/**
	 * PAMELA-D-10: a removed issue stops listening but stays usable (its rule is kept) and listens again once added back; a compound
	 * issue, of which only the contained issues are registered, does not listen; a node dropped because its object left the model stops
	 * listening to that object
	 */
	@Test
	public void testRemovedIssuesAndDroppedNodesStopListening() throws Exception {
		PamelaMetaModel pamelaMetaModel = PamelaMetaModelLibrary.retrieveMetaModel(Library.class);
		PamelaModelFactory factory = new PamelaModelFactory(pamelaMetaModel);
		Library myLibrary = factory.newInstance(Library.class);
		myLibrary.setName("My library");
		Book book = factory.newInstance(Book.class, "Lord of the ring");
		myLibrary.addToBooks(book);
		int unvalidated = listenerCount(book);

		ValidationModel validationModel = new DefaultValidationModel(pamelaMetaModel);
		ValidationReport validationReport = new ValidationReport(validationModel, myLibrary);
		assertEquals(1, validationReport.getErrorsCount());
		int validated = listenerCount(book);

		// A removed issue stops listening, keeps its rule, and listens again once added back
		ValidationError<?, ?> error = (ValidationError<?, ?>) validationReport.getAllErrors().iterator().next();
		ValidationReport.ValidationNode<?> bookNode = bookNode(validationReport, book);
		bookNode.removeFromValidationIssues(error);
		assertEquals(validated - 1, listenerCount(book));
		assertNotNull("a removed issue lost its rule", error.getValidationRule());
		bookNode.addToValidationIssues((ValidationIssue) error);
		assertEquals(validated, listenerCount(book));

		// A compound issue does not listen once its contained issues are in the report, nor after they are removed
		List<ValidationIssue<Book.BookShouldHaveAnISBN, Book>> contained = new ArrayList<>();
		contained.add(new ValidationError<>(null, book, "first"));
		contained.add(new ValidationError<>(null, book, "second"));
		CompoundIssue<Book.BookShouldHaveAnISBN, Book> compound = new CompoundIssue<>(book, contained);
		bookNode.addToValidationIssues((ValidationIssue) compound);
		assertEquals(validated + 2, listenerCount(book));
		bookNode.removeFromValidationIssues(compound);
		assertEquals(validated, listenerCount(book));

		// A book that leaves the library is no longer listened to by the report
		myLibrary.removeFromBooks(book);
		validationReport.revalidate();
		assertEquals(unvalidated, listenerCount(book));
		assertNull(bookNode(validationReport, book));
	}

	@Test
	public void testDeletingValidationReportStopsListening() throws Exception {
		PamelaMetaModel metaModel = PamelaMetaModelLibrary.retrieveMetaModel(Library.class);
		PamelaModelFactory factory = new PamelaModelFactory(metaModel);
		Library library = factory.newInstance(Library.class);
		Book book = factory.newInstance(Book.class, "Lord of the ring");
		library.addToBooks(book);
		int libraryListeners = listenerCount(library);
		int bookListeners = listenerCount(book);

		ValidationReport report = new DefaultValidationModel(metaModel).validate(library);
		assertEquals(1, report.getWarningsCount());
		assertEquals(1, report.getErrorsCount());
		assertTrue(listenerCount(library) > libraryListeners);
		assertTrue(listenerCount(book) > bookListeners);

		report.delete();

		assertEquals("the report still listens to the root object", libraryListeners, listenerCount(library));
		assertEquals("the report still listens to an embedded object", bookListeners, listenerCount(book));
		assertTrue(report.getAllIssues().isEmpty());

		report.delete();
		assertEquals(libraryListeners, listenerCount(library));
		assertEquals(bookListeners, listenerCount(book));
	}

	/**
	 * PAMELA-D-11: "fix all" over issues shown before the first fix. Naming the library revalidates the library and its books, which
	 * replaces the issue of the book: the fix of that stale issue is applied through the issue now in the report, once
	 */
	@Test
	public void testFixAllAfterARevalidation() throws Exception {
		PamelaMetaModel pamelaMetaModel = PamelaMetaModelLibrary.retrieveMetaModel(Library.class);
		PamelaModelFactory factory = new PamelaModelFactory(pamelaMetaModel);
		Library myLibrary = factory.newInstance(Library.class);
		Book book = factory.newInstance(Book.class, "Lord of the ring");
		myLibrary.addToBooks(book);

		ValidationModel validationModel = new DefaultValidationModel(pamelaMetaModel);
		ValidationReport validationReport = new ValidationReport(validationModel, myLibrary);
		assertEquals(1, validationReport.getErrorsCount());
		assertEquals(1, validationReport.getWarningsCount());
		// The issues as shown to the user, the warning of the library first
		List<ValidationIssue<?, ?>> shown = new ArrayList<>(validationReport.getAllWarnings());
		shown.addAll(validationReport.getAllErrors());
		ValidationError<?, ?> errorShown = (ValidationError<?, ?>) validationReport.getAllErrors().iterator().next();

		Book.BookShouldHaveAnISBN.SetUnknownISBN.applications = 0;
		assertEquals(2, validationReport.applyFixes(shown, null));
		assertEquals("Unnamed library", myLibrary.getName());
		assertEquals("unknown", book.getISBN());
		assertEquals(1, Book.BookShouldHaveAnISBN.SetUnknownISBN.applications);
		assertEquals(0, validationReport.getErrorsCount());
		assertEquals(0, validationReport.getWarningsCount());

		// The fix of an issue no longer in the report is not applied, and does not fail
		errorShown.getFixProposals().get(0).apply(true);
		assertEquals(1, Book.BookShouldHaveAnISBN.SetUnknownISBN.applications);
	}

	private static ValidationReport.ValidationNode<?> bookNode(ValidationReport report, Book book) {
		for (ValidationReport.ValidationNode<?> node : report.getRootNode().getChildNodes()) {
			if (node.getObject() == book) {
				return node;
			}
		}
		return null;
	}

	private static int listenerCount(Object object) {
		return ((HasPropertyChangeSupport) object).getPropertyChangeSupport().getPropertyChangeListeners().length;
	}

}
