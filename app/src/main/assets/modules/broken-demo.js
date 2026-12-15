/* Deliberately broken test module. It is not in the catalog: it exists only to
   prove that one failing module cannot take the app down. */
Hell.registerModule({
  id: 'broken-demo',
  render: function () {
    throw new Error('عطل متعمد لاختبار العزل');
  }
});
