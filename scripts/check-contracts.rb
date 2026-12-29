require 'yaml'

folders = %w[cartati-acquereur cartati-switch cartati-emetteur]
folders = ['.'] unless folders.all? { |folder| File.directory?(File.join(folder, 'contracts')) }
contracts = folders.map do |folder|
  Dir[File.join(folder, 'contracts', '*.yaml')].to_h do |path|
    [File.basename(path), File.read(path)]
  end
end
abort 'No OpenAPI contracts found' if contracts.first.empty?
abort 'Contract copies differ across teams' unless contracts.all? { |copy| copy == contracts.first }

documents = contracts.first.transform_values { |body| YAML.safe_load(body, aliases: false) }
def check_references(node, file, documents)
  case node
  when Hash
    if (reference = node['$ref'])
      target, pointer = reference.split('#', 2)
      document = documents.fetch(target.empty? ? file : target)
      pointer.to_s.split('/').drop(1).each do |segment|
        document = document.fetch(segment.gsub('~1', '/').gsub('~0', '~'))
      end
    end
    node.each_value { |child| check_references(child, file, documents) }
  when Array
    node.each { |child| check_references(child, file, documents) }
  end
end
documents.each { |file, document| check_references(document, file, documents) }
puts "Checked references in #{documents.size} contract files across #{folders.size} project(s)."
