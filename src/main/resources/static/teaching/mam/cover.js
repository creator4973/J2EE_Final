const generator = document.querySelector('.mam-generate');
if (generator?.elements.teacher) {
  const group = generator.elements.classId;
  const teacher = generator.elements.teacher;
  const empty = document.querySelector('[data-no-teachers]');
  const filterTeachers = () => {
    teacher.value = '';
    let available = false;
    for (const option of teacher.querySelectorAll('[data-group]')) {
      const matches = option.dataset.group === group.value;
      option.disabled = option.hidden = !matches;
      if (matches) available = true;
    }
    empty.hidden = !group.value || available;
    teacher.disabled = !available;
    generator.querySelector('button[type="submit"]').disabled = !available;
  };
  group.addEventListener('change', filterTeachers);
  filterTeachers();
}

for (const trigger of document.querySelectorAll('.mam-pick[aria-controls]')) {
  const dialog = document.getElementById(trigger.getAttribute('aria-controls'));
  if (!dialog) continue;

  for (const select of dialog.querySelectorAll('select[name="username"]')) {
    const submit = select.form.querySelector('button[type="submit"]');
    select.addEventListener('change', () => { submit.disabled = !select.value; });
  }
  trigger.addEventListener('click', () => {
    for (const details of dialog.querySelectorAll('details')) details.open = false;
    for (const form of dialog.querySelectorAll('form')) {
      form.reset();
      if (form.querySelector('select')) form.querySelector('button[type="submit"]').disabled = true;
    }
    dialog.showModal();
    dialog.querySelector('select')?.focus();
  });
  for (const close of dialog.querySelectorAll('[data-dismiss]')) {
    close.addEventListener('click', () => dialog.close());
  }
}
