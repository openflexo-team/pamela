package org.openflexo.pamela.test.library;

import java.util.List;

import org.openflexo.pamela.AccessibleProxyObject;
import org.openflexo.pamela.annotations.Adder;
import org.openflexo.pamela.annotations.DefineValidationRule;
import org.openflexo.pamela.annotations.Embedded;
import org.openflexo.pamela.annotations.Finder;
import org.openflexo.pamela.annotations.Getter;
import org.openflexo.pamela.annotations.Getter.Cardinality;
import org.openflexo.pamela.annotations.ModelEntity;
import org.openflexo.pamela.annotations.Reindexer;
import org.openflexo.pamela.annotations.Remover;
import org.openflexo.pamela.annotations.Setter;
import org.openflexo.pamela.validation.FixProposal;
import org.openflexo.pamela.validation.Validable;
import org.openflexo.pamela.validation.ValidationIssue;
import org.openflexo.pamela.validation.ValidationRule;
import org.openflexo.pamela.validation.ValidationWarning;

@ModelEntity
public interface Library extends AccessibleProxyObject, Validable {

	@Getter("name")
	public String getName();

	@Setter("name")
	public void setName(String aName);

	@Getter(value = "books", cardinality = Cardinality.LIST)
	@Embedded
	public List<Book> getBooks();

	@Adder("books")
	public void addToBooks(Book aBook);

	@Remover("books")
	public void removeFromBooks(Book aBook);

	@Reindexer("books")
	public void moveBookToIndex(Book aBook, int index);

	@Finder(collection = "books", attribute = "title")
	public Book getBook(String title);

	@DefineValidationRule
	public static class LibraryShouldHaveAName extends ValidationRule<LibraryShouldHaveAName, Library> {
		public LibraryShouldHaveAName() {
			super(Library.class, "Library should have a name");
		}

		@Override
		public ValidationIssue<LibraryShouldHaveAName, Library> applyValidation(Library library) {
			if (library.getName() == null) {
				return new ValidationWarning<>(this, library, "Library has no name", new NameLibrary(library));
			}
			return null;
		}

		/**
		 * A fix that names the library; fixing it revalidates the library and its books, which replaces the issues of the books
		 */
		public static class NameLibrary extends FixProposal<LibraryShouldHaveAName, Library> {
			private final Library library;

			public NameLibrary(Library library) {
				super("name the library");
				this.library = library;
			}

			@Override
			protected void fixAction() {
				library.setName("Unnamed library");
			}
		}
	}

}
